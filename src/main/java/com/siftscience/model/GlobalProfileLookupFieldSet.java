package com.siftscience.model;

import java.util.regex.Pattern;

import com.google.gson.annotations.Expose;
import com.google.gson.annotations.SerializedName;
import com.siftscience.FieldSet;
import com.siftscience.exception.InvalidFieldException;
import com.siftscience.exception.MissingFieldException;

/**
 * Field set for {@code POST /v3/accounts/{accountId}/global_profile/lookup}.
 *
 * <p>{@code email} is required (at most 320 characters after trimming). {@code phone} is optional
 * and, when provided, must be in E.164 format (for example {@code +14806918794}); spaces, hyphens,
 * dots and parentheses are stripped before it is validated and sent. National formats are not
 * accepted.
 *
 * <p>Note that the server records the supplied email (and phone) in the Sift account as a
 * synthetic user on every lookup.
 */
public class GlobalProfileLookupFieldSet extends FieldSet<GlobalProfileLookupFieldSet> {
    // TODO(ATLAS-548): the server will start requiring country codes (E.164) for phone numbers.
    static final Pattern E164_PHONE_PATTERN = Pattern.compile("^\\+[1-9]\\d{7,14}$");
    static final int MAX_EMAIL_LENGTH = 320;

    @Expose @SerializedName("email") private String email;
    @Expose @SerializedName("phone") private String phone;
    private Boolean globalOnly;

    public GlobalProfileLookupFieldSet() {}

    public static GlobalProfileLookupFieldSet fromJson(String json) {
        return gson.fromJson(json, GlobalProfileLookupFieldSet.class);
    }

    public String getEmail() {
        return email;
    }

    public GlobalProfileLookupFieldSet setEmail(String email) {
        this.email = email;
        return this;
    }

    public String getPhone() {
        return phone;
    }

    public GlobalProfileLookupFieldSet setPhone(String phone) {
        this.phone = phone;
        return this;
    }

    /**
     * If true, excludes the requesting tenant's own network connections from the response.
     * Sent as a query parameter only when set; defaults to false server-side.
     */
    public Boolean getGlobalOnly() {
        return globalOnly;
    }

    public GlobalProfileLookupFieldSet setGlobalOnly(Boolean globalOnly) {
        this.globalOnly = globalOnly;
        return this;
    }

    /**
     * Validates the field set and normalizes it in place: the email is trimmed and a blank phone
     * is dropped; otherwise the phone is replaced by its stripped E.164 form.
     */
    @Override
    public void validate() {
        super.validate();

        String trimmedEmail = email == null ? "" : email.trim();
        if (trimmedEmail.isEmpty()) {
            throw new MissingFieldException("'email' is required for a global profile lookup.");
        }
        if (trimmedEmail.length() > MAX_EMAIL_LENGTH) {
            throw new InvalidFieldException(
                    "'email' must be at most " + MAX_EMAIL_LENGTH + " characters.");
        }

        String normalizedPhone = null;
        if (phone != null && !phone.trim().isEmpty()) {
            normalizedPhone = phone.replaceAll("[\\s\\-.()]", "");
            if (!E164_PHONE_PATTERN.matcher(normalizedPhone).matches()) {
                throw new InvalidFieldException("'phone' must be in E.164 format, a leading '+' "
                        + "followed by the country code and number, e.g. \"+14806918794\".");
            }
        }

        email = trimmedEmail;
        phone = normalizedPhone;
    }
}
