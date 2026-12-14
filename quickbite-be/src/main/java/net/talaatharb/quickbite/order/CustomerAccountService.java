package net.talaatharb.quickbite.order;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;
import java.util.regex.Pattern;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

import net.talaatharb.quickbite.order.OrderModels.CustomerProfile;
import net.talaatharb.quickbite.order.OrderModels.DeliveryAddress;
import net.talaatharb.quickbite.order.OrderModels.SavedAddress;

@Service
class CustomerAccountService implements ApplicationRunner {
	private static final Pattern PHONE = Pattern.compile("\\+?[0-9][0-9 ()-]{6,19}");
	private static final String MIGRATION = "order-address-book-v1";
	private final JdbcTemplate jdbc;
	private final TransactionTemplate transactions;

	CustomerAccountService(JdbcTemplate jdbc, PlatformTransactionManager manager) {
		this.jdbc = jdbc;
		this.transactions = new TransactionTemplate(manager);
	}

	@Override
	public void run(ApplicationArguments args) {
		transactions.executeWithoutResult(status -> {
			Integer done = jdbc.queryForObject("SELECT COUNT(*) FROM quickbite_data_migrations WHERE name = ?",
					Integer.class, MIGRATION);
			if (done != null && done > 0) return;
			var rows = jdbc.query("""
					SELECT customer_sub, contact_name, phone, governorate, delivery_area, street_address,
					       building, apartment, delivery_instructions
					FROM customer_orders ORDER BY created_at, id""", (rs, row) ->
					new HistoricalAddress(rs.getString("customer_sub"), new DeliveryAddress(
							rs.getString("contact_name"), rs.getString("phone"), rs.getString("governorate"),
							rs.getString("delivery_area"), rs.getString("street_address"), rs.getString("building"),
							rs.getString("apartment"), rs.getString("delivery_instructions"))));
			for (HistoricalAddress row : rows) {
				ensureProfile(row.subject());
				saveOrderAddress(row.subject(), row.address());
			}
			jdbc.update("INSERT INTO quickbite_data_migrations (name) VALUES (?)", MIGRATION);
		});
	}

	void ensureProfile(String subject) {
		if (subject == null || subject.isBlank()) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "A subject is required");
		Integer existing = jdbc.queryForObject("SELECT COUNT(*) FROM customer_profiles WHERE customer_sub = ?", Integer.class, subject);
		if (existing != null && existing > 0) return;
		try {
			jdbc.update("INSERT INTO customer_profiles (customer_sub) VALUES (?)", subject);
		}
		catch (DuplicateKeyException ignored) {
			// A profile already exists; callers must invoke this outside an active transaction.
		}
	}

	CustomerProfile profile(String subject) {
		if (subject == null || subject.isBlank()) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "A subject is required");
		return jdbc.query("SELECT name, phone FROM customer_profiles WHERE customer_sub = ?",
				rs -> rs.next() ? new CustomerProfile(rs.getString("name"), rs.getString("phone")) : new CustomerProfile(null, null),
				subject);
	}

	CustomerProfile updateProfile(String subject, CustomerProfile profile) {
		if (profile == null || profile.name() == null || profile.name().isBlank() || profile.name().strip().length() > 100)
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Name is required and must be at most 100 characters");
		String phone = profile.phone() == null ? "" : profile.phone().strip();
		if (!phone.isEmpty() && !PHONE.matcher(phone).matches())
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Enter a valid phone number");
		ensureProfile(subject);
		jdbc.update("UPDATE customer_profiles SET name = ?, phone = ? WHERE customer_sub = ?",
				profile.name().strip(), phone.isEmpty() ? null : phone, subject);
		return profile(subject);
	}

	List<SavedAddress> addresses(String subject) {
		if (subject == null || subject.isBlank()) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "A subject is required");
		return jdbc.query("""
				SELECT id, contact_name, phone, governorate, delivery_area, street_address, building,
				       apartment, delivery_instructions
				FROM customer_addresses WHERE customer_sub = ? ORDER BY created_at DESC, id DESC""",
				(rs, row) -> new SavedAddress(rs.getString("id"), rs.getString("contact_name"), rs.getString("phone"),
						rs.getString("governorate"), rs.getString("delivery_area"), rs.getString("street_address"),
						rs.getString("building"), rs.getString("apartment"), rs.getString("delivery_instructions")), subject);
	}

	SavedAddress create(String subject, DeliveryAddress value) {
		DeliveryAddress address = OrderService.normalizeAddress(value);
		ensureProfile(subject);
		return transactions.execute(status -> {
			lock(subject);
			if (exists(subject, hash(address), null)) throw new ResponseStatusException(HttpStatus.CONFLICT, "This address is already saved");
			String id = insert(subject, address);
			return find(subject, id);
		});
	}

	SavedAddress update(String subject, String id, DeliveryAddress value) {
		DeliveryAddress address = OrderService.normalizeAddress(value);
		ensureProfile(subject);
		return transactions.execute(status -> {
			lock(subject);
			find(subject, id);
			if (exists(subject, hash(address), id)) throw new ResponseStatusException(HttpStatus.CONFLICT, "This address is already saved");
			jdbc.update("""
					UPDATE customer_addresses SET address_hash = ?, contact_name = ?, phone = ?, governorate = ?,
					delivery_area = ?, street_address = ?, building = ?, apartment = ?, delivery_instructions = ?
					WHERE customer_sub = ? AND id = ?""",
					hash(address), address.contactName(), address.phone(), address.governorate(), address.area(),
					address.streetAddress(), address.building(), address.apartment(), address.instructions(), subject, id);
			return find(subject, id);
		});
	}

	void delete(String subject, String id) {
		ensureProfile(subject);
		transactions.executeWithoutResult(status -> {
			lock(subject);
			if (jdbc.update("DELETE FROM customer_addresses WHERE customer_sub = ? AND id = ?", subject, id) == 0)
				throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Address not found");
		});
	}

	void saveOrderAddress(String subject, DeliveryAddress address) {
		lock(subject);
		if (!exists(subject, hash(address), null)) insert(subject, address);
	}

	private void lock(String subject) {
		jdbc.queryForObject("SELECT customer_sub FROM customer_profiles WHERE customer_sub = ? FOR UPDATE", String.class, subject);
	}

	private boolean exists(String subject, String hash, String exceptId) {
		Integer count = exceptId == null
				? jdbc.queryForObject("SELECT COUNT(*) FROM customer_addresses WHERE customer_sub = ? AND address_hash = ?",
						Integer.class, subject, hash)
				: jdbc.queryForObject("SELECT COUNT(*) FROM customer_addresses WHERE customer_sub = ? AND address_hash = ? AND id <> ?",
						Integer.class, subject, hash, exceptId);
		return count != null && count > 0;
	}

	private String insert(String subject, DeliveryAddress address) {
		String id = UUID.randomUUID().toString();
		jdbc.update("""
				INSERT INTO customer_addresses (id, customer_sub, address_hash, contact_name, phone, governorate,
				delivery_area, street_address, building, apartment, delivery_instructions)
				VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)""",
				id, subject, hash(address), address.contactName(), address.phone(), address.governorate(),
				address.area(), address.streetAddress(), address.building(), address.apartment(), address.instructions());
		return id;
	}

	private SavedAddress find(String subject, String id) {
		List<SavedAddress> rows = jdbc.query("""
				SELECT id, contact_name, phone, governorate, delivery_area, street_address, building,
				       apartment, delivery_instructions
				FROM customer_addresses WHERE customer_sub = ? AND id = ?""",
				(rs, row) -> new SavedAddress(rs.getString("id"), rs.getString("contact_name"), rs.getString("phone"),
						rs.getString("governorate"), rs.getString("delivery_area"), rs.getString("street_address"),
						rs.getString("building"), rs.getString("apartment"), rs.getString("delivery_instructions")),
				subject, id);
		if (rows.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Address not found");
		return rows.getFirst();
	}

	private static String hash(DeliveryAddress address) {
		StringBuilder data = new StringBuilder();
		for (String value : new String[] {address.contactName(), address.phone(), address.governorate(), address.area(),
				address.streetAddress(), address.building(), address.apartment(), address.instructions()}) {
			if (value == null) data.append("-1:");
			else data.append(value.length()).append(':').append(value);
		}
		try {
			return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(data.toString().getBytes(StandardCharsets.UTF_8)));
		}
		catch (NoSuchAlgorithmException exception) {
			throw new IllegalStateException("SHA-256 is unavailable", exception);
		}
	}

	private record HistoricalAddress(String subject, DeliveryAddress address) {}
}
