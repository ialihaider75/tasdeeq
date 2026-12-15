package com.intellermatrix.tasdeeq.server.shared;

import com.google.i18n.phonenumbers.NumberParseException;
import com.google.i18n.phonenumbers.PhoneNumberUtil;
import com.google.i18n.phonenumbers.Phonenumber.PhoneNumber;

/**
 * Normalises Pakistani phone numbers to E.164, accepting only the MOBILE type (spec §13):
 * mobile number portability means the carrier can never be inferred from the prefix, and a
 * fixed-line number can never receive the reverse-OTP SMS this field exists to validate for.
 */
public final class PhoneNumbers {

    private static final PhoneNumberUtil PHONE_NUMBER_UTIL = PhoneNumberUtil.getInstance();
    private static final String REGION = "PK";

    private PhoneNumbers() {
    }

    public static String normalize(String raw) {
        PhoneNumber parsed;
        try {
            parsed = PHONE_NUMBER_UTIL.parse(raw, REGION);
        } catch (NumberParseException e) {
            throw new InvalidPhoneNumberException("Not a valid Pakistani phone number: " + e.getMessage());
        }

        if (!PHONE_NUMBER_UTIL.isValidNumber(parsed)
                || PHONE_NUMBER_UTIL.getNumberType(parsed) != PhoneNumberUtil.PhoneNumberType.MOBILE) {
            throw new InvalidPhoneNumberException("Not a valid Pakistani mobile number");
        }

        return PHONE_NUMBER_UTIL.format(parsed, PhoneNumberUtil.PhoneNumberFormat.E164);
    }

    public static String mask(String e164) {
        if (e164 == null || e164.length() < 8) {
            return "****";
        }
        String prefix = e164.substring(0, 6);
        String suffix = e164.substring(e164.length() - 3);
        return prefix + "****" + suffix;
    }
}
