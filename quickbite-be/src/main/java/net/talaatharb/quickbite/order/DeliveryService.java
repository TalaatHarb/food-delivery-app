package net.talaatharb.quickbite.order;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import net.talaatharb.quickbite.order.DeliveryModels.*;

@Service
class DeliveryService {
	private final JdbcTemplate jdbc;

	DeliveryService(JdbcTemplate jdbc) {
		this.jdbc = jdbc;
	}

	Tracking customerTracking(String customerSub, String id) {
		List<Tracking> rows = jdbc.query("SELECT * FROM customer_orders WHERE id = ? AND customer_sub = ?",
				(rs, row) -> tracking(rs), id, customerSub);
		if (rows.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found");
		return rows.getFirst();
	}

	Tracking adminTracking(String id) {
		return find(id, false);
	}

	AdminOrderPage listOrders(int page, int size) {
		if (page < 0 || size < 1 || size > 100) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid order pagination");
		}
		List<AdminOrder> rows = jdbc.query("""
				SELECT * FROM customer_orders ORDER BY created_at DESC, id DESC LIMIT ? OFFSET ?""",
				(rs, row) -> new AdminOrder(rs.getString("id"), rs.getString("restaurant_name"),
						rs.getBoolean("sample_data"), rs.getString("status"), rs.getString("currency"),
						rs.getLong("total_minor"), rs.getTimestamp("created_at").toInstant().toString(), tracking(rs)),
				size + 1, (long) page * size);
		return new AdminOrderPage(List.copyOf(rows.subList(0, Math.min(size, rows.size()))), page, rows.size() > size);
	}

	OrderStatistics statistics() {
		// One grouped query keeps totals and status counts from the same database snapshot.
		record CountRow(boolean sample, String state, long count) {}
		List<CountRow> rows = jdbc.query("""
				SELECT sample_data,
				       CASE WHEN sample_data THEN COALESCE(demo_delivery_status, 'NOT_STARTED') ELSE status END AS state,
				       COUNT(*) AS amount
				FROM customer_orders
				GROUP BY sample_data, CASE WHEN sample_data THEN COALESCE(demo_delivery_status, 'NOT_STARTED') ELSE status END
				ORDER BY state""",
				(rs, row) -> new CountRow(rs.getBoolean("sample_data"), rs.getString("state"), rs.getLong("amount")));
		List<StatusCount> real = rows.stream().filter(row -> !row.sample())
				.map(row -> new StatusCount(row.state(), row.count())).toList();
		List<StatusCount> demo = rows.stream().filter(CountRow::sample)
				.map(row -> new StatusCount(row.state(), row.count())).toList();
		return new OrderStatistics(real.stream().mapToLong(StatusCount::count).sum(),
				demo.stream().mapToLong(StatusCount::count).sum(), real, demo);
	}

	@Transactional
	Tracking updateStatus(String id, StatusUpdate request) {
		if (request == null || request.status() == null) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A delivery status is required");
		}
		Tracking current = locked(id, request.expectedVersion());
		if (request.status() != current.nextStatus()) {
			throw new ResponseStatusException(HttpStatus.CONFLICT, "Only the next delivery state is allowed");
		}
		if (request.status() == DeliveryStatus.OUT_FOR_DELIVERY && current.driverName() == null) {
			throw new ResponseStatusException(HttpStatus.CONFLICT, "Assign a driver before recording pickup");
		}
		String column = current.sampleData() ? "demo_delivery_status" : "status";
		jdbc.update("UPDATE customer_orders SET " + column + """
				 = ?, delivery_updated_at = CURRENT_TIMESTAMP, delivery_version = delivery_version + 1 WHERE id = ?""",
				request.status().name(), id);
		return find(id, false);
	}

	@Transactional
	Tracking updateDriver(String id, DriverUpdate request) {
		if (request == null || request.driverName() == null || request.driverName().isBlank()
				|| request.driverName().strip().length() > 100) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Driver name is required and must be at most 100 characters");
		}
		Tracking current = locked(id, request.expectedVersion());
		requireActive(current);
		if (current.status() == DeliveryStatus.OUT_FOR_DELIVERY) {
			throw new ResponseStatusException(HttpStatus.CONFLICT, "The driver cannot change after pickup");
		}
		jdbc.update("""
				UPDATE customer_orders SET driver_name = ?, driver_latitude = NULL, driver_longitude = NULL,
				    driver_location_updated_at = NULL, delivery_updated_at = CURRENT_TIMESTAMP,
				    delivery_version = delivery_version + 1 WHERE id = ?""", request.driverName().strip(), id);
		return find(id, false);
	}

	@Transactional
	Tracking updateLocation(String id, LocationUpdate request) {
		if (request == null || request.latitude() == null || request.longitude() == null
				|| !Double.isFinite(request.latitude()) || !Double.isFinite(request.longitude())
				|| request.latitude() < -90 || request.latitude() > 90
				|| request.longitude() < -180 || request.longitude() > 180) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Enter latitude from -90 to 90 and longitude from -180 to 180");
		}
		Tracking current = locked(id, request.expectedVersion());
		if (!current.sampleData()) {
			throw new ResponseStatusException(HttpStatus.CONFLICT, "Manual location updates are restricted to demo orders");
		}
		requireActive(current);
		if (current.driverName() == null) {
			throw new ResponseStatusException(HttpStatus.CONFLICT, "Assign a demo driver before updating their location");
		}
		jdbc.update("""
				UPDATE customer_orders SET driver_latitude = ?, driver_longitude = ?,
				    driver_location_updated_at = CURRENT_TIMESTAMP, delivery_updated_at = CURRENT_TIMESTAMP,
				    delivery_version = delivery_version + 1 WHERE id = ?""", request.latitude(), request.longitude(), id);
		return find(id, false);
	}

	private Tracking locked(String id, Integer expectedVersion) {
		if (expectedVersion == null || expectedVersion < 0) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A non-negative expectedVersion is required");
		}
		Tracking current = find(id, true);
		if (current.version() != expectedVersion) {
			throw new ResponseStatusException(HttpStatus.CONFLICT, "Delivery changed. Refresh it before trying again.");
		}
		return current;
	}

	private static void requireActive(Tracking current) {
		if (current.status() == null || current.status() == DeliveryStatus.DELIVERED) {
			throw new ResponseStatusException(HttpStatus.CONFLICT, "Delivery must be started and not completed");
		}
	}

	private Tracking find(String id, boolean lock) {
		List<Tracking> rows = jdbc.query("SELECT * FROM customer_orders WHERE id = ?" + (lock ? " FOR UPDATE" : ""),
				(rs, row) -> tracking(rs), id);
		if (rows.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found");
		return rows.getFirst();
	}

	private static Tracking tracking(ResultSet rs) throws SQLException {
		boolean sample = rs.getBoolean("sample_data");
		String rawStatus = rs.getString(sample ? "demo_delivery_status" : "status");
		DeliveryStatus state = rawStatus == null ? null : DeliveryStatus.valueOf(rawStatus);
		DeliveryStatus next = state == null ? DeliveryStatus.AWAITING_RESTAURANT : state.next();
		var updated = rs.getTimestamp("delivery_updated_at");
		var latitude = rs.getObject("driver_latitude", Double.class);
		var longitude = rs.getObject("driver_longitude", Double.class);
		var locationUpdated = rs.getTimestamp("driver_location_updated_at");
		DriverLocation location = latitude == null || longitude == null || locationUpdated == null ? null
				: new DriverLocation(latitude, longitude, locationUpdated.toInstant().toString());
		return new Tracking(rs.getString("id"), sample, state, next, rs.getString("driver_name"), location,
				(updated == null ? rs.getTimestamp("created_at") : updated).toInstant().toString(),
				rs.getInt("delivery_version"));
	}
}
