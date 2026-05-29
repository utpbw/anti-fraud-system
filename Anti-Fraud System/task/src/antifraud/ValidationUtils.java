package antifraud;

import java.util.regex.Pattern;

/** Shared validators for IPv4 addresses and card numbers (Luhn algorithm). */
public final class ValidationUtils {

    private static final Pattern IPV4 = Pattern.compile(
            "^((25[0-5]|2[0-4]\\d|[01]?\\d\\d?)\\.){3}(25[0-5]|2[0-4]\\d|[01]?\\d\\d?)$");

    private ValidationUtils() {}

    public static boolean isValidIp(String ip) {
        return ip != null && IPV4.matcher(ip).matches();
    }

    /** Validates that the string is exactly 16 digits and passes the Luhn checksum. */
    public static boolean isValidCardNumber(String number) {
        if (number == null || !number.matches("\\d{16}")) return false;
        int sum = 0;
        boolean alt = false;
        for (int i = number.length() - 1; i >= 0; i--) {
            int n = number.charAt(i) - '0';
            if (alt) { n *= 2; if (n > 9) n -= 9; }
            sum += n;
            alt = !alt;
        }
        return sum % 10 == 0;
    }
}
