package com.vibematch.model;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;

/**
 * A value object representing the financial allocation for a campaign.
 * <p>
 * Budget is embedded directly within the Campaign entity and does not have its own table.
 * It encapsulates the budget amount and the currency in which it is expressed.
 * </p>
 *
 * @author Karabo Motsileng
 * @version 1.0
 * @since 2026-05-05
 */
@Embeddable
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Budget {

    /**
     * The budget amount in the specified currency.
     */
    @Column(precision = 19, scale = 2)
    private BigDecimal amount;

    /**
     * The three-letter ISO 4217 currency code (e.g., "USD", "GBP", "ZAR").
     */
    @Column(length = 3, nullable = false)
    private String currency;

    /**
     * Returns a human-readable string combining the amount and currency code.
     * <p>
     * Example outputs: "USD 50,000.00", "ZAR 1,250,000.50"
     * </p>
     *
     * @return formatted string in the format "[CURRENCY_CODE] [formatted amount]"
     */
    public String formatAmount() {
        if (amount == null || currency == null) {
            return "N/A";
        }
        DecimalFormatSymbols symbols = DecimalFormatSymbols.getInstance(Locale.US);
        DecimalFormat df = new DecimalFormat("#,##0.00", symbols);
        return String.format("%s %s", currency, df.format(amount));
    }

    /**
     * Checks whether a proposed amount is within the campaign's budget limit.
     * <p>
     * This method is used to determine whether a spend would exceed the budget
     * before committing to a creator partnership or production cost.
     * </p>
     *
     * @param proposed the proposed amount to check against the budget
     * @return true if the proposed amount is less than or equal to the budget amount,
     *         false otherwise
     */
    public boolean isWithinLimit(BigDecimal proposed) {
        if (amount == null || proposed == null) {
            return false;
        }
        return proposed.compareTo(amount) <= 0;
    }
}
