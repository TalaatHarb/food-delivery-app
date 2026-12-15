package net.talaatharb.quickbite.order;

import java.util.List;

final class DeliveryModels {
	private DeliveryModels() {}

	enum DeliveryStatus {
		AWAITING_RESTAURANT, CONFIRMED, PREPARING, READY_FOR_PICKUP, OUT_FOR_DELIVERY, DELIVERED;

		DeliveryStatus next() {
			return this == DELIVERED ? null : values()[ordinal() + 1];
		}
	}

	record DriverLocation(double latitude, double longitude, String updatedAt) {}

	record Tracking(String orderId, boolean sampleData, DeliveryStatus status, DeliveryStatus nextStatus,
			String driverName, DriverLocation location, String updatedAt, int version) {}

	record StatusUpdate(DeliveryStatus status, Integer expectedVersion) {}
	record DriverUpdate(String driverName, Integer expectedVersion) {}
	record LocationUpdate(Double latitude, Double longitude, Integer expectedVersion) {}

	record AdminOrder(String id, String restaurantName, boolean sampleData, String status,
			String currency, long totalMinor, String createdAt, Tracking tracking) {}
	record AdminOrderPage(List<AdminOrder> items, int page, boolean hasNext) {}
	record StatusCount(String status, long count) {}
	record OrderStatistics(long realTotal, long demoTotal, List<StatusCount> real, List<StatusCount> demo) {}
}
