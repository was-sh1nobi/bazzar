package com.revokers.bazzar.shop.util;

import java.util.Locale;

public final class Format {

    private Format() {
    }

    public static String price(double value) {
        if (value == Math.floor(value) && !Double.isInfinite(value)) {
            return String.valueOf((long) value);
        }
        return String.format(Locale.ROOT, "%.2f", value);
    }

    public static String titleCase(String input) {
        StringBuilder sb = new StringBuilder();
        String[] words = input.toLowerCase(Locale.ROOT).split("_");
        for (String word : words) {
            if (!word.isEmpty()) {
                sb.append(Character.toUpperCase(word.charAt(0)))
                        .append(word.substring(1))
                        .append(' ');
            }
        }
        return sb.toString().trim();
    }
}