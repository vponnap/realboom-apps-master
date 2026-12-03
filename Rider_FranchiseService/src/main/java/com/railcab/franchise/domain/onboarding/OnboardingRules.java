package com.railcab.franchise.domain.onboarding;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Currency;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Normalises and validates onboarding data: every string is trimmed (an empty one becomes null), codes are upper-cased, account
 * numbers, IBANs and routing codes are upper-cased with spaces and hyphens removed. The first broken rule is reported as an
 * {@link OnboardingValidationException} with the field and a translatable key. Pure: no state, no I/O (the date of today and the
 * moment of a submission are passed in).
 */
public final class OnboardingRules {

    private static final Set<String> ISO_COUNTRIES = Set.of(Locale.getISOCountries());
    private static final Pattern NUMBER = Pattern.compile(OnboardingConstants.NUMBER_PATTERN);
    private static final Pattern DMS_ID = Pattern.compile(OnboardingConstants.DMS_ID_PATTERN);
    private static final Pattern ACCOUNT_NUMBER = Pattern.compile(OnboardingConstants.ACCOUNT_NUMBER_PATTERN);
    private static final Pattern IFSC = Pattern.compile(OnboardingConstants.IFSC_PATTERN);
    private static final Pattern ABA = Pattern.compile(OnboardingConstants.ABA_PATTERN);
    private static final Pattern SORT_CODE = Pattern.compile(OnboardingConstants.SORT_CODE_PATTERN);
    private static final Pattern SWIFT = Pattern.compile(OnboardingConstants.SWIFT_PATTERN);

    private OnboardingRules() {
    }

    // ---- KYC documents --------------------------------------------------------------------------------------------------

    /**
     * The draft as a new, SUBMITTED document with the given id, submitter and time.
     *
     * @throws OnboardingValidationException at the first rule the draft breaks
     */
    public static KycDocument document(KycDocumentDraft draft, String id, String submittedBy, Instant submittedAt) {
        KycDocumentDraft d = draft == null ? new KycDocumentDraft(null, null, null, null, null) : draft;
        KycDocumentType type = parse(KycDocumentType.class, code(d.type()), OnboardingConstants.FIELD_TYPE,
                OnboardingConstants.INVALID_DOCUMENT_TYPE);
        String number = number(d.number(), OnboardingConstants.MAX_DOCUMENT_NUMBER, OnboardingConstants.FIELD_NUMBER,
                OnboardingConstants.INVALID_DOCUMENT_NUMBER);
        String dmsId = dmsId(d.dmsDocumentId(), OnboardingConstants.FIELD_DMS_DOCUMENT_ID);
        String fileName = limited(required(text(d.fileName()), OnboardingConstants.FIELD_FILE_NAME), OnboardingConstants.MAX_FILE_NAME,
                OnboardingConstants.FIELD_FILE_NAME);
        String contentType = limited(text(d.contentType()), OnboardingConstants.MAX_CONTENT_TYPE, OnboardingConstants.FIELD_CONTENT_TYPE);
        return new KycDocument(id, type, number, dmsId, fileName, contentType, ReviewStatus.SUBMITTED, null, submittedBy, submittedAt,
                null, null);
    }

    /** A franchise that already has {@code existing} documents may take one more. */
    public static void requireRoomForDocument(int existing) {
        if (existing >= OnboardingConstants.MAX_DOCUMENTS) {
            throw new OnboardingValidationException(OnboardingConstants.FIELD_KYC_DOCUMENTS, OnboardingConstants.TOO_MANY_DOCUMENTS);
        }
    }

    // ---- reviews --------------------------------------------------------------------------------------------------------

    /** A decision (VERIFY or REJECT); a rejection needs a reason, a verification ignores it. */
    public static Review review(String decision, String reason) {
        ReviewDecision parsed = parse(ReviewDecision.class, code(decision), OnboardingConstants.FIELD_DECISION,
                OnboardingConstants.INVALID_DECISION);
        if (parsed == ReviewDecision.VERIFY) {
            return new Review(parsed, null);
        }
        String text = text(reason);
        if (text == null) {
            throw new OnboardingValidationException(OnboardingConstants.FIELD_REASON, OnboardingConstants.REASON_REQUIRED);
        }
        return new Review(parsed, limited(text, OnboardingConstants.MAX_REASON, OnboardingConstants.FIELD_REASON));
    }

    // ---- bank account ---------------------------------------------------------------------------------------------------

    /**
     * The draft as a valid, normalised, SUBMITTED account (not yet saved: no version, time or author, no review).
     *
     * @throws OnboardingValidationException at the first rule the draft breaks
     */
    public static BankAccount bankAccount(BankAccountDraft draft) {
        BankAccountDraft d = draft == null ? new BankAccountDraft(null, null, null, null, null, null, null, null, null, null) : draft;
        String holderName = limited(required(text(d.holderName()), OnboardingConstants.FIELD_HOLDER_NAME), OnboardingConstants.MAX_HOLDER_NAME,
                OnboardingConstants.FIELD_HOLDER_NAME);
        String country = required(code(d.country()), OnboardingConstants.FIELD_COUNTRY);
        if (!ISO_COUNTRIES.contains(country)) {
            throw new OnboardingValidationException(OnboardingConstants.FIELD_COUNTRY, OnboardingConstants.INVALID_COUNTRY);
        }
        String currency = currency(required(code(d.currency()), OnboardingConstants.FIELD_CURRENCY), OnboardingConstants.FIELD_CURRENCY);
        String bankName = limited(text(d.bankName()), OnboardingConstants.MAX_BANK_NAME, OnboardingConstants.FIELD_BANK_NAME);
        String iban = iban(compact(d.iban()), country);
        String accountNumber = accountNumber(compact(d.accountNumber()), iban != null);
        RoutingType routingType = routingType(country);
        String routingCode = routingCode(compact(d.routingCode()), routingType, iban != null);
        String proofId = dmsId(d.proofDmsDocumentId(), OnboardingConstants.FIELD_PROOF_DMS_DOCUMENT_ID);
        String proofFileName = limited(required(text(d.proofFileName()), OnboardingConstants.FIELD_PROOF_FILE_NAME),
                OnboardingConstants.MAX_FILE_NAME, OnboardingConstants.FIELD_PROOF_FILE_NAME);
        return new BankAccount(holderName, country, currency, bankName, accountNumber, iban, routingCode,
                routingCode == null ? null : routingType, proofId, proofFileName, ReviewStatus.SUBMITTED, null, null, null, null, null, null);
    }

    /** The kind of routing code a country's accounts use. */
    public static RoutingType routingType(String country) {
        return switch (country) {
            case OnboardingConstants.COUNTRY_IN -> RoutingType.IFSC;
            case OnboardingConstants.COUNTRY_US -> RoutingType.ABA;
            case OnboardingConstants.COUNTRY_GB -> RoutingType.SORT_CODE;
            default -> RoutingType.SWIFT;
        };
    }

    private static String iban(String iban, String country) {
        boolean ibanCountry = OnboardingConstants.IBAN_COUNTRIES.contains(country);
        if (iban == null) {
            if (OnboardingConstants.IBAN_REQUIRED_COUNTRIES.contains(country)) {
                throw new OnboardingValidationException(OnboardingConstants.FIELD_IBAN, OnboardingConstants.REQUIRED);
            }
            return null;
        }
        if (!ibanCountry || !Iban.isValid(iban)) {
            throw new OnboardingValidationException(OnboardingConstants.FIELD_IBAN, OnboardingConstants.INVALID_IBAN);
        }
        return iban;
    }

    /** Required unless an IBAN identifies the account; when given it must look like an account number. */
    private static String accountNumber(String accountNumber, boolean hasIban) {
        if (accountNumber == null) {
            if (hasIban) {
                return null;
            }
            throw new OnboardingValidationException(OnboardingConstants.FIELD_ACCOUNT_NUMBER, OnboardingConstants.REQUIRED);
        }
        if (!ACCOUNT_NUMBER.matcher(accountNumber).matches()) {
            throw new OnboardingValidationException(OnboardingConstants.FIELD_ACCOUNT_NUMBER, OnboardingConstants.INVALID_ACCOUNT_NUMBER);
        }
        return accountNumber;
    }

    /** IFSC and ABA are required; a sort code is required unless an IBAN is given; SWIFT/BIC is optional. */
    private static String routingCode(String routingCode, RoutingType type, boolean hasIban) {
        boolean required = switch (type) {
            case IFSC, ABA -> true;
            case SORT_CODE -> !hasIban;
            case SWIFT -> false;
        };
        if (routingCode == null) {
            if (required) {
                throw new OnboardingValidationException(OnboardingConstants.FIELD_ROUTING_CODE, OnboardingConstants.REQUIRED);
            }
            return null;
        }
        Pattern pattern = switch (type) {
            case IFSC -> IFSC;
            case ABA -> ABA;
            case SORT_CODE -> SORT_CODE;
            case SWIFT -> SWIFT;
        };
        if (!pattern.matcher(routingCode).matches()) {
            throw new OnboardingValidationException(OnboardingConstants.FIELD_ROUTING_CODE, OnboardingConstants.INVALID_ROUTING_CODE);
        }
        return routingCode;
    }

    // ---- agreement ------------------------------------------------------------------------------------------------------

    /**
     * The draft as a valid, normalised agreement (not yet saved: no version, author or time). {@code today} is the business date
     * of the injected clock: an agreement cannot be signed after it.
     *
     * @throws OnboardingValidationException at the first rule the draft breaks
     */
    public static Agreement agreement(AgreementDraft draft, LocalDate today) {
        AgreementDraft d = draft == null ? new AgreementDraft(null, null, null, null, null, null, null, null, null, null) : draft;
        String number = required(number(d.agreementNumber(), OnboardingConstants.MAX_AGREEMENT_NUMBER, OnboardingConstants.FIELD_AGREEMENT_NUMBER,
                OnboardingConstants.INVALID_DOCUMENT_NUMBER), OnboardingConstants.FIELD_AGREEMENT_NUMBER);
        LocalDate signedOn = required(date(d.signedOn(), OnboardingConstants.FIELD_SIGNED_ON), OnboardingConstants.FIELD_SIGNED_ON);
        if (signedOn.isAfter(today)) {
            throw new OnboardingValidationException(OnboardingConstants.FIELD_SIGNED_ON, OnboardingConstants.SIGNED_IN_FUTURE);
        }
        LocalDate startsOn = required(date(d.startsOn(), OnboardingConstants.FIELD_STARTS_ON), OnboardingConstants.FIELD_STARTS_ON);
        LocalDate endsOn = date(d.endsOn(), OnboardingConstants.FIELD_ENDS_ON);
        if (endsOn != null && endsOn.isBefore(startsOn)) {
            throw new OnboardingValidationException(OnboardingConstants.FIELD_ENDS_ON, OnboardingConstants.END_BEFORE_START);
        }
        String renewalCode = required(code(d.renewal()), OnboardingConstants.FIELD_RENEWAL);
        AgreementRenewal renewal = parse(AgreementRenewal.class, renewalCode, OnboardingConstants.FIELD_RENEWAL, OnboardingConstants.INVALID_RENEWAL);
        MoneyAmount deposit = deposit(d.securityDeposit());
        String copyId = dmsId(d.signedCopyDmsDocumentId(), OnboardingConstants.FIELD_SIGNED_COPY_DMS_DOCUMENT_ID);
        String copyName = limited(required(text(d.signedCopyFileName()), OnboardingConstants.FIELD_SIGNED_COPY_FILE_NAME),
                OnboardingConstants.MAX_FILE_NAME, OnboardingConstants.FIELD_SIGNED_COPY_FILE_NAME);
        return new Agreement(number, signedOn, startsOn, endsOn, renewal, Boolean.TRUE.equals(d.exclusiveTerritory()), deposit, copyId,
                copyName, null, null, null);
    }

    /** No deposit, or one of zero or more in a real currency, with no more decimals than the currency has. */
    private static MoneyAmount deposit(MoneyAmount deposit) {
        if (deposit == null || (deposit.value() == null && text(deposit.code()) == null)) {
            return null;
        }
        String code = currency(required(code(deposit.code()), OnboardingConstants.FIELD_DEPOSIT_CODE), OnboardingConstants.FIELD_DEPOSIT_CODE);
        BigDecimal value = deposit.value();
        if (value == null) {
            throw new OnboardingValidationException(OnboardingConstants.FIELD_DEPOSIT_VALUE, OnboardingConstants.REQUIRED);
        }
        int digits = Math.max(Currency.getInstance(code).getDefaultFractionDigits(), 0);
        BigDecimal stripped = value.stripTrailingZeros();
        if (value.signum() < 0 || Math.max(stripped.scale(), 0) > digits) {
            throw new OnboardingValidationException(OnboardingConstants.FIELD_DEPOSIT_VALUE, OnboardingConstants.INVALID_AMOUNT);
        }
        return new MoneyAmount(code, value.setScale(digits));
    }

    // ---- shared helpers -------------------------------------------------------------------------------------------------

    /** Trimmed text, or null when null or blank. */
    static String text(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.strip();
        return trimmed.isEmpty() ? null : trimmed;
    }

    /** Trimmed, upper-cased code, or null when null or blank. */
    static String code(String value) {
        String text = text(value);
        return text == null ? null : text.toUpperCase(Locale.ROOT);
    }

    /** Upper-cased with spaces and hyphens removed, or null when nothing is left. */
    static String compact(String value) {
        if (value == null) {
            return null;
        }
        String compact = value.replaceAll(OnboardingConstants.ACCOUNT_SEPARATORS_PATTERN, "").toUpperCase(Locale.ROOT);
        return compact.isEmpty() ? null : compact;
    }

    private static String number(String value, int max, String field, String invalidKey) {
        String text = limited(text(value), max, field);
        if (text != null && !NUMBER.matcher(text).matches()) {
            throw new OnboardingValidationException(field, invalidKey);
        }
        return text;
    }

    private static String dmsId(String value, String field) {
        String text = required(text(value), field);
        if (!DMS_ID.matcher(text).matches()) {
            throw new OnboardingValidationException(field, OnboardingConstants.INVALID_DMS_DOCUMENT);
        }
        return text;
    }

    private static String currency(String code, String field) {
        try {
            Currency.getInstance(code);
            return code;
        } catch (IllegalArgumentException e) {
            throw new OnboardingValidationException(field, OnboardingConstants.INVALID_CURRENCY);
        }
    }

    private static LocalDate date(String value, String field) {
        String text = text(value);
        if (text == null) {
            return null;
        }
        try {
            return LocalDate.parse(text);
        } catch (DateTimeParseException e) {
            throw new OnboardingValidationException(field, OnboardingConstants.INVALID_DATE);
        }
    }

    private static <E extends Enum<E>> E parse(Class<E> type, String code, String field, String invalidKey) {
        if (code != null) {
            for (E constant : type.getEnumConstants()) {
                if (constant.name().equals(code)) {
                    return constant;
                }
            }
        }
        throw new OnboardingValidationException(field, invalidKey);
    }

    private static <T> T required(T value, String field) {
        if (value == null) {
            throw new OnboardingValidationException(field, OnboardingConstants.REQUIRED);
        }
        return value;
    }

    private static String limited(String value, int max, String field) {
        if (value != null && value.codePointCount(0, value.length()) > max) {
            throw new OnboardingValidationException(field, OnboardingConstants.TOO_LONG);
        }
        return value;
    }
}
