package com.company.logicstic.service.report;

import com.company.logicstic.common.CurrencyGuard;
import com.company.logicstic.entity.Expense;
import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import lombok.Getter;

/** Adds up expenses of one currency by category. */
@Getter
final class ExpenseTotals {

    private final int rows;
    private BigDecimal total = BigDecimal.ZERO;
    private int ambiguousTruckLinks;
    private final Map<String, BigDecimal> amounts = new HashMap<>();
    private final Map<String, Integer> counts = new HashMap<>();

    ExpenseTotals(List<Expense> expenses, String currency) {
        rows = expenses.size();
        for (Expense expense : expenses) {
            if (expense.getAmountAmount() != null) {
                CurrencyGuard.requireSameCurrency(currency, expense.getAmountCurrency());
                add(expense);
            }
        }
    }

    private void add(Expense expense) {
        String category = expense.getCategory() == null || expense.getCategory().isBlank()
                ? "UNCATEGORIZED"
                : expense.getCategory().trim().toUpperCase(Locale.ROOT);
        total = total.add(expense.getAmountAmount());
        amounts.merge(category, expense.getAmountAmount(), BigDecimal::add);
        counts.merge(category, 1, Integer::sum);
        if (expense.getTruck() != null
                && expense.getTruckExpenseTruck() != null
                && !expense.getTruck()
                        .getId()
                        .equals(expense.getTruckExpenseTruck().getId())) {
            ambiguousTruckLinks++;
        }
    }

    Set<String> categories() {
        return amounts.keySet();
    }

    BigDecimal amount(String category) {
        return amounts.getOrDefault(category, BigDecimal.ZERO);
    }

    int count(String category) {
        return counts.getOrDefault(category, 0);
    }
}
