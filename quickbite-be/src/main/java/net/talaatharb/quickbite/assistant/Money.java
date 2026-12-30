package net.talaatharb.quickbite.assistant;

import java.math.BigDecimal;
import java.util.Currency;

/** Formats stored minor units as amounts such as "120.50 EGP", because models misread minor units. */
final class Money {
	private Money() {}

	static String text(long minor, String currency) {
		int digits = Math.max(0, Currency.getInstance(currency).getDefaultFractionDigits());
		return BigDecimal.valueOf(minor, digits).toPlainString() + " " + currency;
	}
}
