package net.talaatharb.quickbite.order;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;
import java.util.regex.Pattern;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

import net.talaatharb.quickbite.order.OrderModels.CartItemRequest;
import net.talaatharb.quickbite.order.OrderModels.DeliveryAddress;
import net.talaatharb.quickbite.order.OrderModels.OrderDetails;
import net.talaatharb.quickbite.order.OrderModels.OrderLine;
import net.talaatharb.quickbite.order.OrderModels.OrderQuote;
import net.talaatharb.quickbite.order.OrderModels.OrderPage;
import net.talaatharb.quickbite.order.OrderModels.OrderSummary;
import net.talaatharb.quickbite.order.OrderModels.PlaceOrderRequest;
import net.talaatharb.quickbite.order.OrderModels.PlaceOrderResult;

@Service
class OrderService {
	private static final String CASH_ON_DELIVERY = "CASH_ON_DELIVERY";
	private static final Pattern PHONE = Pattern.compile("\\+?[0-9][0-9 ()-]{6,19}");
	private final JdbcTemplate jdbc;
	private final TransactionTemplate transactions;
	private final long defaultDeliveryFeeMinor;
	private final int defaultTaxBasisPoints;
	private final String defaultCurrency;

	OrderService(JdbcTemplate jdbc, PlatformTransactionManager transactionManager,
			@Value("${quickbite.orders.default-delivery-fee-minor:2500}") long defaultDeliveryFeeMinor,
			@Value("${quickbite.orders.default-tax-basis-points:1400}") int defaultTaxBasisPoints,
			@Value("${quickbite.orders.default-currency:EGP}") String defaultCurrency) {
		if (defaultDeliveryFeeMinor < 0 || defaultTaxBasisPoints < 0 || defaultTaxBasisPoints > 10000
				|| !defaultCurrency.matches("[A-Z]{3}")) {
			throw new IllegalArgumentException("Invalid default order pricing configuration");
		}
		this.jdbc = jdbc;
		this.transactions = new TransactionTemplate(transactionManager);
		this.defaultDeliveryFeeMinor = defaultDeliveryFeeMinor;
		this.defaultTaxBasisPoints = defaultTaxBasisPoints;
		this.defaultCurrency = defaultCurrency;
	}

	OrderQuote quote(PlaceOrderRequest request) {
		return transactions.execute(status -> calculateQuote(request, false));
	}

	OrderPage listOrders(String customerSub, int page, int size) {
		if (page < 0 || size < 1 || size > 100) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid order pagination");
		}
		List<OrderSummary> rows = jdbc.query("""
				SELECT id, restaurant_name, sample_data, status, currency, total_minor, created_at
				FROM customer_orders WHERE customer_sub = ?
				ORDER BY created_at DESC, id DESC LIMIT ? OFFSET ?""",
				(rs, row) -> new OrderSummary(rs.getString("id"), rs.getString("restaurant_name"),
						rs.getBoolean("sample_data"), rs.getString("status"), rs.getString("currency"),
						rs.getLong("total_minor"), rs.getTimestamp("created_at").toInstant().toString()),
				customerSub, size + 1, (long) page * size);
		return new OrderPage(List.copyOf(rows.subList(0, Math.min(size, rows.size()))), page, rows.size() > size);
	}

	List<DeliveryAddress> savedAddresses(String customerSub) {
		return jdbc.query("""
				SELECT contact_name, phone, governorate, delivery_area, street_address, building,
				       apartment, delivery_instructions
				FROM customer_orders WHERE customer_sub = ?
				GROUP BY contact_name, phone, governorate, delivery_area, street_address, building,
				         apartment, delivery_instructions
				ORDER BY MAX(created_at) DESC, street_address, building""",
				(rs, row) -> new DeliveryAddress(rs.getString("contact_name"), rs.getString("phone"),
						rs.getString("governorate"), rs.getString("delivery_area"), rs.getString("street_address"),
						rs.getString("building"), rs.getString("apartment"), rs.getString("delivery_instructions")),
				customerSub);
	}

	PlaceOrderResult placeOrder(String customerSub, String idempotencyKey, PlaceOrderRequest request) {
		validateIdempotencyKey(idempotencyKey);
		validateRequest(request);
		if (request.expectedTotalMinor() == null || request.expectedTotalMinor() < 0) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Review the server quote before placing the order");
		}
		String requestHash = requestHash(request);
		OrderDetails existing = findOrderByKey(customerSub, idempotencyKey);
		if (existing != null) return replay(existing, requestHash, customerSub, idempotencyKey);

		try {
			PlaceOrderResult result = transactions.execute(status -> {
				OrderDetails concurrent = findOrderByKey(customerSub, idempotencyKey);
				if (concurrent != null) return replay(concurrent, requestHash, customerSub, idempotencyKey);
				OrderQuote quote = calculateQuote(request, true);
				if (quote.totalMinor() != request.expectedTotalMinor()) {
					throw new ResponseStatusException(HttpStatus.CONFLICT,
							"Order pricing changed; request a new quote before placing the order");
				}
				String id = UUID.randomUUID().toString();
				String state = quote.sampleData() ? "DEMO_ONLY" : "AWAITING_RESTAURANT";
				DeliveryAddress address = normalizeAddress(request.address());
				jdbc.update("""
						INSERT INTO customer_orders (
						    id, customer_sub, idempotency_key, request_hash, restaurant_id, restaurant_name, sample_data, status,
						    payment_method, currency, contact_name, phone, governorate, delivery_area,
						    street_address, building, apartment, delivery_instructions, subtotal_minor,
						    delivery_fee_minor, tax_basis_points, tax_minor, total_minor)
						VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)""",
						id, customerSub, idempotencyKey, requestHash, quote.restaurantId(), quote.restaurantName(),
						quote.sampleData(), state,
						CASH_ON_DELIVERY, quote.currency(), address.contactName(), address.phone(), address.governorate(),
						address.area(), address.streetAddress(), address.building(), address.apartment(), address.instructions(),
						quote.subtotalMinor(), quote.deliveryFeeMinor(), quote.taxBasisPoints(), quote.taxMinor(),
						quote.totalMinor());
				for (OrderLine line : quote.items()) {
					jdbc.update("""
							INSERT INTO customer_order_items
							    (order_id, menu_item_id, name, quantity, unit_price_minor, line_total_minor)
							VALUES (?, ?, ?, ?, ?, ?)""", id, line.menuItemId(), line.name(), line.quantity(),
							line.unitPriceMinor(), line.lineTotalMinor());
				}
				return new PlaceOrderResult(findOrder(customerSub, id), false);
			});
			if (result == null) throw new IllegalStateException("Order transaction returned no result");
			return result;
		}
		catch (DuplicateKeyException exception) {
			OrderDetails concurrent = findOrderByKey(customerSub, idempotencyKey);
			if (concurrent == null) throw exception;
			return replay(concurrent, requestHash, customerSub, idempotencyKey);
		}
	}

	OrderDetails getOrder(String customerSub, String orderId) {
		OrderDetails order = findOrder(customerSub, orderId);
		if (order == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found");
		return order;
	}

	private OrderQuote calculateQuote(PlaceOrderRequest request, boolean lockRestaurant) {
		validateRequest(request);
		String restaurantSql = """
				SELECT id, name, location, governorate, sample_data, ordering_enabled,
				       delivery_fee_minor, tax_basis_points
				FROM restaurants WHERE id = ?""" + (lockRestaurant ? " FOR UPDATE" : "");
		List<Restaurant> restaurants = jdbc.query(restaurantSql, (rs, row) -> new Restaurant(rs.getString("id"),
				rs.getString("name"), rs.getString("location"), rs.getString("governorate"),
				rs.getBoolean("sample_data"), rs.getBoolean("ordering_enabled"),
				rs.getObject("delivery_fee_minor", Long.class), rs.getObject("tax_basis_points", Integer.class)),
				request.restaurantId());
		if (restaurants.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Restaurant not found");
		Restaurant restaurant = restaurants.getFirst();
		if (!restaurant.orderingEnabled()) {
			throw new ResponseStatusException(HttpStatus.CONFLICT, "This restaurant is not accepting orders");
		}
		DeliveryAddress address = normalizeAddress(request.address());
		List<String> deliveryAreas = jdbc.queryForList(
				"SELECT area FROM restaurant_delivery_areas WHERE restaurant_id = ?", String.class, restaurant.id());
		boolean covered = !deliveryAreas.isEmpty()
				? deliveryAreas.stream().anyMatch(area -> equalArea(area, address.area()))
				: restaurant.governorate() != null && !restaurant.governorate().isBlank()
						? equalArea(restaurant.governorate(), address.governorate())
						: equalArea(restaurant.location(), address.area());
		if (!covered) throw new ResponseStatusException(HttpStatus.CONFLICT, "Delivery address is outside this restaurant's service area");

		var lines = new ArrayList<OrderLine>();
		String currency = null;
		long subtotal = 0;
		for (CartItemRequest item : request.items()) {
			String itemSql = """
					SELECT id, name, price_minor, currency, sample_data FROM menu_items
					WHERE id = ? AND restaurant_id = ?""" + (lockRestaurant ? " FOR UPDATE" : "");
			var menuItems = jdbc.query(itemSql, (rs, row) -> new MenuItem(rs.getString("id"), rs.getString("name"),
					rs.getLong("price_minor"), rs.getString("currency"), rs.getBoolean("sample_data")),
					item.menuItemId(), restaurant.id());
			if (menuItems.isEmpty()) {
				throw new ResponseStatusException(HttpStatus.CONFLICT, "A menu item is no longer available");
			}
			MenuItem menuItem = menuItems.getFirst();
			if (menuItem.sampleData() != restaurant.sampleData()) {
				throw new ResponseStatusException(HttpStatus.CONFLICT, "Sample and real menu items cannot be ordered together");
			}
			if (currency != null && !currency.equals(menuItem.currency())) {
				throw new ResponseStatusException(HttpStatus.CONFLICT, "All items in an order must use the same currency");
			}
			currency = menuItem.currency();
			long lineTotal;
			try {
				lineTotal = Math.multiplyExact(menuItem.priceMinor(), item.quantity());
				subtotal = Math.addExact(subtotal, lineTotal);
			}
			catch (ArithmeticException exception) {
				throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Order total is too large");
			}
			lines.add(new OrderLine(menuItem.id(), menuItem.name(), item.quantity(), menuItem.priceMinor(),
					lineTotal, menuItem.currency()));
		}
		long deliveryFee = restaurant.deliveryFeeMinor() == null ? defaultDeliveryFeeMinor : restaurant.deliveryFeeMinor();
		int taxBasisPoints = restaurant.taxBasisPoints() == null ? defaultTaxBasisPoints : restaurant.taxBasisPoints();
		if (deliveryFee < 0 || taxBasisPoints < 0 || taxBasisPoints > 10000) {
			throw new IllegalStateException("Restaurant order pricing configuration is invalid");
		}
		if (restaurant.deliveryFeeMinor() == null && !defaultCurrency.equals(currency)) {
			throw new ResponseStatusException(HttpStatus.CONFLICT,
					"Delivery pricing is not configured for this order currency");
		}
		long tax = BigDecimal.valueOf(subtotal).multiply(BigDecimal.valueOf(taxBasisPoints))
				.divide(BigDecimal.valueOf(10000), 0, RoundingMode.HALF_UP).longValueExact();
		long total;
		try {
			total = Math.addExact(Math.addExact(subtotal, deliveryFee), tax);
		}
		catch (ArithmeticException exception) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Order total is too large");
		}
		return new OrderQuote(restaurant.id(), restaurant.name(), restaurant.sampleData(), currency,
				List.copyOf(lines), subtotal, deliveryFee, taxBasisPoints, tax, total);
	}

	private static void validateRequest(PlaceOrderRequest request) {
		if (request == null || request.restaurantId() == null || request.restaurantId().isBlank()
				|| request.restaurantId().length() > 36 || request.items() == null || request.items().isEmpty()
				|| request.items().size() > 20 || request.items().stream().anyMatch(item -> item == null
						|| item.menuItemId() == null || item.menuItemId().isBlank() || item.menuItemId().length() > 80
						|| item.quantity() < 1 || item.quantity() > 99)
				|| request.items().stream().map(CartItemRequest::menuItemId).distinct().count() != request.items().size()) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid restaurant or cart items");
		}
		if (!CASH_ON_DELIVERY.equals(request.paymentMethod())) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Only cash on delivery is currently available");
		}
		normalizeAddress(request.address());
	}

	private static DeliveryAddress normalizeAddress(DeliveryAddress address) {
		if (address == null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Delivery address is required");
		String contactName = required(address.contactName(), 100, "Contact name");
		String phone = required(address.phone(), 25, "Phone number");
		String governorate = required(address.governorate(), 100, "Governorate");
		String area = required(address.area(), 100, "Delivery area");
		String street = required(address.streetAddress(), 300, "Street address");
		String building = required(address.building(), 100, "Building");
		String apartment = optional(address.apartment(), 100, "Apartment");
		String instructions = optional(address.instructions(), 500, "Delivery instructions");
		if (!PHONE.matcher(phone).matches()) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Enter a valid contact phone number");
		}
		return new DeliveryAddress(contactName, phone, governorate, area, street, building, apartment, instructions);
	}

	private static String required(String value, int maxLength, String label) {
		String clean = value == null ? "" : value.strip();
		if (clean.isBlank() || clean.length() > maxLength) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, label + " is required and must be at most " + maxLength + " characters");
		}
		return clean;
	}

	private static String optional(String value, int maxLength, String label) {
		String clean = value == null ? "" : value.strip();
		if (clean.length() > maxLength) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, label + " must be at most " + maxLength + " characters");
		}
		return clean.isEmpty() ? null : clean;
	}

	private static boolean equalArea(String left, String right) {
		return left != null && right != null && left.strip().equalsIgnoreCase(right.strip());
	}

	private static void validateIdempotencyKey(String key) {
		try {
			if (key == null || !UUID.fromString(key).toString().equalsIgnoreCase(key)) throw new IllegalArgumentException();
		}
		catch (IllegalArgumentException exception) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A valid Idempotency-Key UUID is required");
		}
	}

	private String requestHash(PlaceOrderRequest request) {
		try {
			DeliveryAddress address = normalizeAddress(request.address());
			StringBuilder canonical = new StringBuilder();
			appendHashField(canonical, request.restaurantId());
			appendHashField(canonical, request.paymentMethod());
			appendHashField(canonical, address.contactName());
			appendHashField(canonical, address.phone());
			appendHashField(canonical, address.governorate());
			appendHashField(canonical, address.area());
			appendHashField(canonical, address.streetAddress());
			appendHashField(canonical, address.building());
			appendHashField(canonical, address.apartment());
			appendHashField(canonical, address.instructions());
			request.items().stream().sorted(Comparator.comparing(CartItemRequest::menuItemId))
					.forEach(item -> {
						appendHashField(canonical, item.menuItemId());
						canonical.append(item.quantity()).append(';');
					});
			return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
					.digest(canonical.toString().getBytes(StandardCharsets.UTF_8)));
		}
		catch (NoSuchAlgorithmException exception) {
			throw new IllegalStateException("SHA-256 is unavailable", exception);
		}
	}

	private static void appendHashField(StringBuilder target, String value) {
		if (value == null) target.append("-1:");
		else target.append(value.length()).append(':').append(value);
	}

	private PlaceOrderResult replay(OrderDetails existing, String requestHash, String customerSub, String key) {
		String existingHash = jdbc.queryForObject(
				"SELECT request_hash FROM customer_orders WHERE customer_sub = ? AND idempotency_key = ?",
				String.class, customerSub, key);
		if (!MessageDigest.isEqual(existingHash.getBytes(StandardCharsets.US_ASCII),
				requestHash.getBytes(StandardCharsets.US_ASCII))) {
			throw new ResponseStatusException(HttpStatus.CONFLICT,
					"Idempotency key was already used for a different order");
		}
		return new PlaceOrderResult(existing, true);
	}

	private OrderDetails findOrderByKey(String customerSub, String key) {
		List<String> ids = jdbc.queryForList(
				"SELECT id FROM customer_orders WHERE customer_sub = ? AND idempotency_key = ?",
				String.class, customerSub, key);
		return ids.isEmpty() ? null : findOrder(customerSub, ids.getFirst());
	}

	private OrderDetails findOrder(String customerSub, String id) {
		String sql = """
				SELECT o.id, o.restaurant_id, o.restaurant_name, o.sample_data, o.status,
				       o.payment_method, o.currency, o.contact_name, o.phone, o.governorate, o.delivery_area,
				       o.street_address, o.building, o.apartment, o.delivery_instructions, o.subtotal_minor,
				       o.delivery_fee_minor, o.tax_basis_points, o.tax_minor, o.total_minor, o.created_at
				FROM customer_orders o
				WHERE o.id = ? AND o.customer_sub = ?""";
		List<OrderDetails> rows = jdbc.query(sql, (rs, row) -> {
			var address = new DeliveryAddress(rs.getString("contact_name"), rs.getString("phone"),
					rs.getString("governorate"), rs.getString("delivery_area"), rs.getString("street_address"),
					rs.getString("building"), rs.getString("apartment"), rs.getString("delivery_instructions"));
			var items = jdbc.query("""
					SELECT menu_item_id, name, quantity, unit_price_minor, line_total_minor
					FROM customer_order_items WHERE order_id = ? ORDER BY name, menu_item_id""",
					(itemRs, itemRow) -> new OrderLine(itemRs.getString("menu_item_id"), itemRs.getString("name"),
							itemRs.getInt("quantity"), itemRs.getLong("unit_price_minor"),
							itemRs.getLong("line_total_minor"), rs.getString("currency")), rs.getString("id"));
			return new OrderDetails(rs.getString("id"), rs.getString("restaurant_id"), rs.getString("restaurant_name"),
					rs.getBoolean("sample_data"), rs.getString("status"), rs.getString("payment_method"),
					rs.getString("currency"), items, address, rs.getLong("subtotal_minor"),
					rs.getLong("delivery_fee_minor"), rs.getInt("tax_basis_points"), rs.getLong("tax_minor"),
					rs.getLong("total_minor"), rs.getTimestamp("created_at").toInstant().toString());
		}, id, customerSub);
		return rows.isEmpty() ? null : rows.getFirst();
	}

	private record Restaurant(String id, String name, String location, String governorate,
			boolean sampleData, boolean orderingEnabled, Long deliveryFeeMinor, Integer taxBasisPoints) {}
	private record MenuItem(String id, String name, long priceMinor, String currency, boolean sampleData) {}
}
