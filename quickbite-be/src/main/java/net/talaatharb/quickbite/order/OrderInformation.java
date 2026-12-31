package net.talaatharb.quickbite.order;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import net.talaatharb.quickbite.order.DeliveryModels.Tracking;
import net.talaatharb.quickbite.order.OrderModels.OrderDetails;
import net.talaatharb.quickbite.order.OrderModels.OrderSummary;

/** Read-only order and delivery information for other modules. Contact and address details are left out. */
@Service
public class OrderInformation {
	public record Item(String name, int quantity, long unitPriceMinor, long lineTotalMinor) {}

	/** deliveryStatus is null for a demo order whose delivery has not been started. */
	public record CustomerOrder(String id, String restaurantName, boolean sampleData, String deliveryStatus, String currency,
			List<Item> items, long subtotalMinor, long deliveryFeeMinor, long taxMinor, long totalMinor, String paymentMethod,
			String placedAt, String updatedAt) {}

	/** UNKNOWN means the address lacks the part this restaurant's coverage is defined by. */
	public enum Coverage { COVERED, NOT_COVERED, UNKNOWN }

	/** Coverage is decided by area or by governorate; servedPlaces lists the matching values. A null fee is not configured. */
	public record DeliveryOption(String restaurantId, String restaurantName, boolean sampleData, boolean orderingEnabled,
			Coverage coverage, boolean coveredByGovernorate, List<String> servedPlaces, Long deliveryFeeMinor, String currency,
			int taxBasisPoints, Integer minutesMin, Integer minutesMax, List<String> paymentMethods) {}

	private final JdbcTemplate jdbc;
	private final OrderService orders;
	private final DeliveryService deliveries;

	OrderInformation(JdbcTemplate jdbc, OrderService orders, DeliveryService deliveries) {
		this.jdbc = jdbc;
		this.orders = orders;
		this.deliveries = deliveries;
	}

	/** The customer's own orders, newest first. */
	public List<CustomerOrder> recentOrders(String customerSub, int limit) {
		return orders.listOrders(customerSub, 0, limit).items().stream().map(OrderSummary::id)
				.map(id -> order(customerSub, id)).flatMap(Optional::stream).toList();
	}

	/** Empty when the order does not exist or belongs to someone else. */
	public Optional<CustomerOrder> order(String customerSub, String orderId) {
		OrderDetails order;
		Tracking tracking;
		try {
			order = orders.getOrder(customerSub, orderId);
			tracking = deliveries.customerTracking(customerSub, orderId);
		} catch (ResponseStatusException exception) {
			if (exception.getStatusCode().value() == 404) return Optional.empty();
			throw exception;
		}
		return Optional.of(new CustomerOrder(order.id(), order.restaurantName(), order.sampleData(),
				tracking.status() == null ? null : tracking.status().name(), order.currency(),
				order.items().stream().map(item -> new Item(item.name(), item.quantity(), item.unitPriceMinor(), item.lineTotalMinor())).toList(),
				order.subtotalMinor(), order.deliveryFeeMinor(), order.taxMinor(), order.totalMinor(), order.paymentMethod(),
				order.createdAt(), tracking.updatedAt()));
	}

	public Optional<DeliveryOption> deliveryOption(String restaurantId, String governorate, String area) {
		List<String> areas = jdbc.queryForList(
				"SELECT area FROM restaurant_delivery_areas WHERE restaurant_id = ? ORDER BY area", String.class, restaurantId);
		List<String> currencies = jdbc.queryForList(
				"SELECT DISTINCT currency FROM menu_items WHERE restaurant_id = ?", String.class, restaurantId);
		String currency = currencies.size() == 1 ? currencies.getFirst() : null;
		return jdbc.query("""
				SELECT id, name, location, governorate, sample_data, ordering_enabled, delivery_fee_minor, tax_basis_points,
				       delivery_minutes_min, delivery_minutes_max
				FROM restaurants WHERE id = ?""", (rs, row) -> {
			String restaurantGovernorate = rs.getString("governorate");
			boolean byGovernorate = areas.isEmpty() && restaurantGovernorate != null && !restaurantGovernorate.isBlank();
			List<String> served = !areas.isEmpty() ? areas : List.of(byGovernorate ? restaurantGovernorate : rs.getString("location"));
			Coverage coverage = (byGovernorate ? governorate : area).isBlank() ? Coverage.UNKNOWN
					: OrderService.covers(areas, restaurantGovernorate, rs.getString("location"), governorate, area)
							? Coverage.COVERED : Coverage.NOT_COVERED;
			return new DeliveryOption(rs.getString("id"), rs.getString("name"), rs.getBoolean("sample_data"),
					rs.getBoolean("ordering_enabled"), coverage, byGovernorate, List.copyOf(served),
					currency == null ? null : orders.deliveryFee(rs.getObject("delivery_fee_minor", Long.class), currency), currency,
					orders.taxBasisPoints(rs.getObject("tax_basis_points", Integer.class)),
					rs.getObject("delivery_minutes_min", Integer.class), rs.getObject("delivery_minutes_max", Integer.class),
					List.of(OrderService.CASH_ON_DELIVERY));
		}, restaurantId).stream().findFirst();
	}

	/** Restaurants accepting orders that deliver to the address, using the same coverage rule as {@link OrderService#covers}. */
	public List<DeliveryOption> deliveringTo(String governorate, String area, int limit) {
		String place = area.strip().toLowerCase(Locale.ROOT);
		return jdbc.queryForList("""
				SELECT id FROM restaurants r WHERE ordering_enabled = TRUE AND (
				    EXISTS (SELECT 1 FROM restaurant_delivery_areas a WHERE a.restaurant_id = r.id AND lower(trim(a.area)) = ?)
				    OR (NOT EXISTS (SELECT 1 FROM restaurant_delivery_areas a WHERE a.restaurant_id = r.id)
				        AND lower(trim(CASE WHEN trim(COALESCE(governorate, '')) <> '' THEN governorate ELSE location END))
				            = CASE WHEN trim(COALESCE(governorate, '')) <> '' THEN CAST(? AS VARCHAR(200)) ELSE CAST(? AS VARCHAR(200)) END))
				ORDER BY lower(name), id LIMIT ?""", String.class,
				place, governorate.strip().toLowerCase(Locale.ROOT), place, limit).stream()
				.map(id -> deliveryOption(id, governorate, area)).flatMap(Optional::stream).toList();
	}
}
