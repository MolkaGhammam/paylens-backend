package com.paylens.payment;

import com.paylens.api.ApiException;
import java.math.BigInteger;
import java.util.regex.Pattern;
import org.springframework.http.HttpStatus;

/** A Tunisian RIB: 20 digits, the last two a key over the first 18. */
public final class Rib {

    private static final Pattern DIGITS = Pattern.compile("^\\d{20}$");
    private static final BigInteger NINETY_SEVEN = BigInteger.valueOf(97);

    private Rib() {}

    /** Returns the RIB without spaces, or refuses it with RIB_FORMAT_INVALID or RIB_KEY_INVALID. */
    public static String parse(String text) {
        String rib = text == null ? "" : text.replace(" ", "");
        if (!DIGITS.matcher(rib).matches()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "RIB_FORMAT_INVALID");
        }
        if (key(rib.substring(0, 18)) != Integer.parseInt(rib.substring(18))) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "RIB_KEY_INVALID");
        }
        return rib;
    }

    /** key = 97 - ((first 18 digits x 100) mod 97). */
    static int key(String first18) {
        return 97 - new BigInteger(first18 + "00").mod(NINETY_SEVEN).intValue();
    }
}
