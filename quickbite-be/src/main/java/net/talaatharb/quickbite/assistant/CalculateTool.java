package net.talaatharb.quickbite.assistant;

import java.math.BigDecimal;
import java.math.MathContext;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Component;

import tools.jackson.databind.JsonNode;

@Component
class CalculateTool implements AssistantTool {
	private static final int MAX_LENGTH = 1000;
	private static final int MAX_DEPTH = 64;
	private static final int MAX_NUMBER_LENGTH = 100;
	private static final MathContext DIVISION = MathContext.DECIMAL128;
	private static final MathContext DISPLAY = new MathContext(30);

	@Override
	public String name() {
		return "calculate";
	}

	@Override
	public String description() {
		return "Calculates an arithmetic expression exactly. Use it for every calculation, such as totals, splitting a bill or percentages.";
	}

	@Override
	public List<Parameter> parameters() {
		return List.of(new Parameter("expression", "string", "Numbers with + - * / % and parentheses, for example (120.50*2+25)/3. "
				+ "% is the remainder; write 14 percent of 200 as 200*0.14. Do not use currency names or thousands separators.", true));
	}

	@Override
	public Object run(JsonNode arguments, String userId) {
		String expression = arguments.path("expression").asString("").strip();
		if (expression.isEmpty()) throw new ToolException("expression is required");
		if (expression.length() > MAX_LENGTH) throw new ToolException("The expression is too long");
		return Map.of("result", new Parser(expression.replace('\u00d7', '*').replace('\u00f7', '/').replace('\u2212', '-')).parse());
	}

	private static final class Parser {
		private final String text;
		private int position;
		private int depth;
		private boolean divided;

		Parser(String text) {
			this.text = text;
		}

		String parse() {
			BigDecimal value = sum();
			if (peek() != 0) throw unexpected();
			// Rounding hides the last digits of an inexact division, so 1/3*3 is 1.
			if (divided) value = value.round(DISPLAY);
			return value.signum() == 0 ? "0" : value.stripTrailingZeros().toPlainString();
		}

		private BigDecimal sum() {
			BigDecimal value = product();
			while (true) {
				if (accept('+')) value = value.add(product());
				else if (accept('-')) value = value.subtract(product());
				else return value;
			}
		}

		private BigDecimal product() {
			BigDecimal value = signed();
			while (true) {
				if (accept('*')) value = value.multiply(signed());
				else if (accept('/')) {
					value = value.divide(divisor(), DIVISION);
					divided = true;
				} else if (accept('%')) value = value.remainder(divisor());
				else return value;
			}
		}

		private BigDecimal divisor() {
			BigDecimal value = signed();
			if (value.signum() == 0) throw new ToolException("Cannot divide by zero");
			return value;
		}

		private BigDecimal signed() {
			if (++depth > MAX_DEPTH) throw new ToolException("The expression is nested too deeply");
			try {
				if (accept('-')) return signed().negate();
				if (accept('+')) return signed();
				if (!accept('(')) return number();
				BigDecimal value = sum();
				if (!accept(')')) throw new ToolException("A closing parenthesis is missing");
				return value;
			} finally {
				depth--;
			}
		}

		private BigDecimal number() {
			peek();
			int start = position;
			while (position < text.length() && (isDigit(text.charAt(position)) || text.charAt(position) == '.')) position++;
			String number = text.substring(start, position);
			if (number.length() > MAX_NUMBER_LENGTH) throw new ToolException("A number is too long");
			if (!number.matches("\\d+(\\.\\d*)?|\\.\\d+")) throw unexpected();
			return new BigDecimal(number);
		}

		private boolean accept(char expected) {
			if (peek() != expected) return false;
			position++;
			return true;
		}

		/** The next character that is not a space, or 0 at the end. */
		private char peek() {
			while (position < text.length() && Character.isWhitespace(text.charAt(position))) position++;
			return position < text.length() ? text.charAt(position) : 0;
		}

		private static boolean isDigit(char character) {
			return character >= '0' && character <= '9';
		}

		private ToolException unexpected() {
			return new ToolException("The expression is not valid near character " + Math.min(position + 1, text.length()));
		}
	}
}
