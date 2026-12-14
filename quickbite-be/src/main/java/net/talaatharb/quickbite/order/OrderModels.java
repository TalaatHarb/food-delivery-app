package net.talaatharb.quickbite.order;

import java.util.List;

final class OrderModels {
	private OrderModels() {}

	record CartItemRequest(String menuItemId, int quantity) {}

	record DeliveryAddress(String contactName, String phone, String governorate, String area,
			String streetAddress, String building, String apartment, String instructions) {}

	record SavedAddress(String id, String contactName, String phone, String governorate, String area,
			String streetAddress, String building, String apartment, String instructions) {}

	record CustomerProfile(String name, String phone) {}

	record PlaceOrderRequest(String restaurantId, List<CartItemRequest> items,
			DeliveryAddress address, String paymentMethod, Long expectedTotalMinor) {}

	record OrderLine(String menuItemId, String name, int quantity, long unitPriceMinor,
			long lineTotalMinor, String currency) {}

	record OrderQuote(String restaurantId, String restaurantName, boolean sampleData, String currency,
			List<OrderLine> items, long subtotalMinor, long deliveryFeeMinor, int taxBasisPoints,
			long taxMinor, long totalMinor) {}

	record OrderSummary(String id, String restaurantName, boolean sampleData, String status,
			String currency, long totalMinor, String createdAt) {}

	record OrderPage(List<OrderSummary> items, int page, boolean hasNext) {}

	record OrderDetails(String id, String restaurantId, String restaurantName, boolean sampleData,
			String status, String paymentMethod, String currency, List<OrderLine> items,
			DeliveryAddress address, long subtotalMinor, long deliveryFeeMinor,
			int taxBasisPoints, long taxMinor, long totalMinor, String createdAt) {}

	record PlaceOrderResult(OrderDetails order, boolean replayed) {}
}
