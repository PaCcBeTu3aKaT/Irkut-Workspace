package org.irkut.idea.codeInsight;

import java.math.BigInteger;

public final class IrkutLiteralTypes {
    private IrkutLiteralTypes() {}

    public static String numeric(String expression) {
        String s = expression.strip();
        if (s.matches("-?[0-9]+(?:_[0-9]+)*(?:\\.[0-9]+(?:_[0-9]+)*)?(?:[eE][+-]?[0-9]+(?:_[0-9]+)*)?[fF]")) return "дробное32";
        if (s.matches("-?[0-9][0-9_]*(?:\\.[0-9][0-9_]*)?(?:[eE][+-]?[0-9][0-9_]*)")
                || s.matches("-?[0-9][0-9_]*\\.[0-9][0-9_]*")) return "дробное64";
        if (!s.matches("-?(?:[0-9][0-9_]*|0[xX][0-9a-fA-F_]+|0[bB][01_]+)")) return null;
        s = s.replace("_", "");
        boolean negative = s.startsWith("-");
        if (negative) s = s.substring(1);
        int radix = 10;
        if (s.startsWith("0x") || s.startsWith("0X")) { radix = 16; s = s.substring(2); }
        if (s.startsWith("0b") || s.startsWith("0B")) { radix = 2; s = s.substring(2); }
        try {
            BigInteger n = new BigInteger(s, radix);
            if (negative) n = n.negate();
            if (negative && n.equals(BigInteger.valueOf(Integer.MIN_VALUE))) return null;
            return n.bitLength() <= 31 ? "целое32" : n.bitLength() <= 63 ? "целое64" : null;
        } catch (NumberFormatException ex) { return null; }
    }
}
