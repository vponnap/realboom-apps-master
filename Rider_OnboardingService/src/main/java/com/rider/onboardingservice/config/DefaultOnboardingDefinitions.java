package com.rider.onboardingservice.config;

import com.rider.onboardingservice.domain.OnboardingDomainConstants;
import com.rider.onboardingservice.dto.FieldType;
import com.rider.onboardingservice.dto.OnboardingSchemaDefinition;
import com.rider.onboardingservice.dto.SchemaField;
import com.rider.onboardingservice.dto.SchemaStep;
import com.rider.onboardingservice.integration.dms.DmsConstants;
import com.rider.onboardingservice.integration.provisioning.ApplicationProvisioningConstants;
import com.rider.onboardingservice.service.BuiltInAnswerRuleConstants;
import com.rider.onboardingservice.vehicletype.application.VehicleTypeOptionsConstants;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * The default CUSTOMER/DRIVER onboarding step/field definitions. Extracted out of
 * {@link DefaultOnboardingSeeder} (which only seeds these once, on first boot, via
 * {@code seedIfAbsent}'s "no schema version yet" check) so the exact same definition is also
 * reachable on demand -- see AdminOnboardingSchemaController's default-schema endpoint, used by
 * AdminWeb's "Load Defaults" button to let an admin re-sync a type whose published schema
 * predates a later change to these definitions (seeding never overwrites an existing version).
 */
public final class DefaultOnboardingDefinitions {

    public static final Map<String, java.util.function.Supplier<OnboardingSchemaDefinition>> BY_CODE = Map.of(
            OnboardingDomainConstants.TYPE_CUSTOMER, DefaultOnboardingDefinitions::customerDefinition,
            OnboardingDomainConstants.TYPE_DRIVER, DefaultOnboardingDefinitions::driverDefinition,
            ApplicationProvisioningConstants.MATRIMONY_MEMBER_TYPE, DefaultOnboardingDefinitions::matrimonyMemberDefinition,
            ApplicationProvisioningConstants.MATRIMONY_AGENT_MEMBER_TYPE, DefaultOnboardingDefinitions::matrimonyAgentMemberDefinition
    );

    private DefaultOnboardingDefinitions() {
    }

    public static OnboardingSchemaDefinition customerDefinition() {
        SchemaStep personalInfo = step("personal_info", "Personal Details",
                personName("fullName", "Full Name", true, BuiltInAnswerRuleConstants.PERSON_NAME_MAX_LENGTH),
                // Required to actually create the Rider_UAM account once this submission is
                // approved -- see AccountProvisioningService, which reads this exact key.
                phone("mobile", "Mobile Number", true),
                email("email", "Email Address", true),
                date("dateOfBirth", "Date of Birth", false),
                select("homeCity", "Home City", true,
                        "Bengaluru", "Mumbai", "Delhi NCR", "Hyderabad", "Chennai", "Pune", "Kolkata", "Other"));

        SchemaStep emergencyContact = step("emergency_contact", "Emergency Contact",
                text("emergencyContactName", "Emergency Contact Name", true, 3, 80),
                phone("emergencyContactPhone", "Emergency Contact Phone", true));

        SchemaStep preferences = step("preferences", "Preferences",
                select("preferredLanguage", "Preferred Language", true,
                        "English", "Hindi", "Kannada", "Tamil", "Telugu", "Marathi"),
                pattern("referralCode", "Referral Code", false, "^[A-Z0-9]{6,10}$",
                        "Referral code must be 6-10 uppercase letters/digits"),
                checkbox("acceptTerms", "I accept the Terms of Service and Privacy Policy", true));

        return definition(personalInfo, emergencyContact, preferences);
    }

    public static OnboardingSchemaDefinition driverDefinition() {
        SchemaStep personalInfo = step("personal_info", "Personal & Vehicle Details",
                personName("fullName", "Full Name (as per ID)", true, BuiltInAnswerRuleConstants.PERSON_NAME_MAX_LENGTH),
                // Required to actually create the Rider_UAM account once this submission is
                // approved -- see AccountProvisioningService, which reads this exact key.
                phone("mobile", "Mobile Number", true),
                email("email", "Email Address", true),
                date("dateOfBirth", "Date of Birth", true),
                // Served with the organization's active vehicle types from Rider_ConfigService; the listed codes are used
                // only while that lookup is switched off (onboarding.vehicle-types.enabled=false).
                vehicleTypeSelect(),
                pattern("vehicleRegistrationNumber", "Vehicle Registration Number", true,
                        "^[A-Z]{2}[0-9]{2}[A-Z]{1,2}[0-9]{4}$", "Enter a valid registration number, e.g. KA01AB1234"));

        SchemaStep identityDocuments = step("identity_documents", "Identity & Vehicle Documents",
                driverDocument("aadhaarCard", "Aadhaar Card", true, DmsConstants.TYPE_DRIVER_AADHAAR),
                driverDocument("drivingLicense", "Driving License (front)", true, DmsConstants.TYPE_DRIVING_LICENCE),
                driverDocument("vehicleRc", "Vehicle RC Book", true, DmsConstants.TYPE_VEHICLE_RC),
                driverDocument("vehicleInsurance", "Vehicle Insurance", true, DmsConstants.TYPE_VEHICLE_INSURANCE),
                driverDocument("profilePhoto", "Profile Photo", true, DmsConstants.TYPE_DRIVER_PHOTO));

        SchemaStep bankDetails = step("bank_details", "Bank Details for Payouts",
                personName("accountHolderName", "Account Holder Name", true, BuiltInAnswerRuleConstants.ACCOUNT_HOLDER_NAME_MAX_LENGTH),
                pattern("accountNumber", "Bank Account Number", true, "^[0-9]{9,18}$", "Enter a valid bank account number"),
                pattern("ifscCode", "IFSC Code", true, "^[A-Z]{4}0[A-Z0-9]{6}$", "Enter a valid IFSC code, e.g. HDFC0001234"),
                // Same rule as Rider_DispatchService's DriverValidationConstants.UPI_ID_PATTERN; kept on the payout account.
                pattern("upiId", "UPI ID (optional)", false, "^[a-zA-Z0-9._-]{2,256}@[a-zA-Z]{2,64}$",
                        "Enter a valid UPI ID, e.g. name@bank"),
                driverDocument("cancelledCheque", "Cancelled Cheque / Passbook Photo", true, DmsConstants.TYPE_DRIVER_BANK_PROOF));

        return definition(personalInfo, identityDocuments, bankDetails);
    }

    /**
     * The same steps, fields and rules as the matrimony app's hardcoded create-profile wizard
     * (matrimonial-flutter: create_profile_wizard_screen.dart), so the profile the applicant describes here is exactly
     * the one the matrimony API's CreateProfileRequest accepts. Field keys are that request's property names, and
     * select options are the API's enum codes (the driver form does the same), so no translation is needed later.
     *
     * Required, as in the app: name, gender, date of birth, marital status and the live selfie. A first step is added
     * for what the app collects at sign-up instead: 'mobile' and 'email', which account creation reads by key (see
     * AccountProvisioningService), plus consent. Community, religion, mother tongue, education and profession are
     * free text here; the app offers ops-managed suggestions for them, which are advisory in the API too.
     */
    public static OnboardingSchemaDefinition matrimonyMemberDefinition() {
        SchemaStep contact = step("contact", "Contact Details",
                phone("mobile", "Mobile Number", true),
                email("email", "Email Address", true),
                pattern("referralCode", "Referral Code", false, "^[A-Z0-9]{6,10}$",
                        "Referral code must be 6-10 uppercase letters/digits"));

        List<SchemaStep> profile = profileSteps();

        SchemaStep verification = step("verification", "Verify With a Live Photo",
                document("selfie", "Live selfie", true, DmsConstants.CUSTOMER_DOCUMENTS_CATEGORY, DmsConstants.TYPE_CUSTOMER_PHOTO),
                checkbox("acceptTerms", "I accept the Terms of Service and Privacy Policy", true));

        List<SchemaStep> steps = new ArrayList<>();
        steps.add(contact);
        steps.addAll(profile);
        steps.add(verification);
        return definition(steps.toArray(new SchemaStep[0]));
    }

    /**
     * Registration by an agent on the customer's behalf (the matrimony ops "Add customer" screen): the account contact,
     * the same profile steps and field keys as {@link #matrimonyMemberDefinition()}, then the offline payment the agent
     * collected, with the agent's consent that they collected it (no selfie or terms step -- the customer verifies and accepts later in their own app). The
     * schema model has no conditional requirements, so 'paymentMode' is optional here and the matrimony API requires it
     * whenever 'feeCollected' is true, and the consent when the deployment asks for it. Payment modes are offline only; the plan and the amount come from the matrimony API, never a form field.
     */
    public static OnboardingSchemaDefinition matrimonyAgentMemberDefinition() {
        SchemaStep account = step("account", "Customer Account",
                email("email", "Email Address", true),
                phone("mobile", "Mobile Number", true));

        SchemaStep payment = step("payment", "Onboarding Fee",
                checkbox("feeCollected", "Onboarding fee collected from the customer", false),
                select("paymentMode", "Payment mode", false, "CASH", "UPI", "BANK_TRANSFER", "CHEQUE", "OTHER"),
                text("paymentReference", "Payment reference", false, null, 200),
                checkbox("consentCollected", "I confirm I have collected the amount shown for the chosen plan from the customer", false));

        List<SchemaStep> steps = new ArrayList<>();
        steps.add(account);
        steps.addAll(profileSteps());
        steps.add(payment);
        return definition(steps.toArray(new SchemaStep[0]));
    }

    /** The profile steps shared by the member's own form and the agent's: same keys, options and limits as the API's CreateProfileRequest. */
    private static List<SchemaStep> profileSteps() {
        String nameMessage = "Enter a valid name (letters, spaces, . ' -)";

        SchemaStep basics = step("basics", "The Basics",
                pattern("fullName", "Full name", true, "^[a-zA-Z][a-zA-Z .'-]{1,99}$",
                        "Enter your full name (letters, spaces, . ' -)"),
                select("gender", "Gender", true, "MALE", "FEMALE"),
                date("dateOfBirth", "Date of birth", true),
                select("maritalStatus", "Marital status", true,
                        "NEVER_MARRIED", "DIVORCED", "WIDOWED", "AWAITING_DIVORCE"));

        SchemaStep communityFaith = step("community_faith", "Community & Faith",
                text("community", "Community", false, null, 100),
                text("religion", "Religion", false, null, 100),
                text("motherTongue", "Mother tongue", false, null, 100),
                text("gothram", "Gothram", false, null, 100),
                text("nakshatra", "Nakshatra", false, null, 100));

        SchemaStep educationCareer = step("education_career", "Education & career",
                text("education", "Education", false, null, 100),
                text("profession", "Profession", false, null, 100),
                number("annualIncome", "Annual income", false, 0.0, null));

        SchemaStep location = step("location", "Where You Live",
                pattern("country", "Country", false, "^[a-zA-Z][a-zA-Z .'-]{1,99}$", nameMessage),
                pattern("state", "State", false, "^[a-zA-Z][a-zA-Z .'-]{1,99}$", nameMessage),
                pattern("city", "City", false, "^[a-zA-Z][a-zA-Z .'-]{1,99}$", nameMessage));

        SchemaStep lifestyleFamily = step("lifestyle_family", "Lifestyle & Family",
                number("heightCm", "Height (cm)", false, 50.0, 272.0),
                select("diet", "Diet", false, "VEGETARIAN", "NON_VEGETARIAN", "EGGETARIAN", "VEGAN"),
                select("bodyType", "Body type", false, "SLIM", "AVERAGE", "ATHLETIC", "HEAVY"),
                select("familyType", "Family type", false, "NUCLEAR", "JOINT"),
                select("familyValues", "Family values", false, "TRADITIONAL", "MODERATE", "LIBERAL"),
                select("createdBy", "Profile managed by", false, "SELF", "PARENT", "SIBLING", "RELATIVE", "FRIEND"));

        SchemaStep aboutYou = step("about_you", "About You",
                text("aboutMe", "About me", false, null, 500));

        return List.of(basics, communityFaith, educationCareer, location, lifestyleFamily, aboutYou);
    }

    // ── Field builders ──────────────────────────────────────────────────────

    private static OnboardingSchemaDefinition definition(SchemaStep... steps) {
        OnboardingSchemaDefinition definition = new OnboardingSchemaDefinition();
        definition.setSteps(List.of(steps));
        return definition;
    }

    private static SchemaStep step(String key, String title, SchemaField... fields) {
        SchemaStep step = new SchemaStep();
        step.setKey(key);
        step.setTitle(title);
        step.setFields(List.of(fields));
        return step;
    }

    private static SchemaField base(String key, String label, FieldType type, boolean required) {
        SchemaField field = new SchemaField();
        field.setKey(key);
        field.setLabel(label);
        field.setType(type);
        field.setRequired(required);
        return field;
    }

    private static SchemaField text(String key, String label, boolean required, Integer minLength, Integer maxLength) {
        SchemaField field = base(key, label, FieldType.TEXT, required);
        field.setMinLength(minLength);
        field.setMaxLength(maxLength);
        return field;
    }

    /** A person-name TEXT field: the shared name pattern and message, plus the name's length limits. */
    private static SchemaField personName(String key, String label, boolean required, int maxLength) {
        SchemaField field = text(key, label, required, BuiltInAnswerRuleConstants.PERSON_NAME_MIN_LENGTH, maxLength);
        field.setPattern(BuiltInAnswerRuleConstants.PERSON_NAME_REGEX);
        field.setPatternErrorMessage(BuiltInAnswerRuleConstants.PERSON_NAME_FIELD_MESSAGE);
        return field;
    }

    private static SchemaField pattern(String key, String label, boolean required, String pattern, String patternErrorMessage) {
        SchemaField field = base(key, label, FieldType.TEXT, required);
        field.setPattern(pattern);
        field.setPatternErrorMessage(patternErrorMessage);
        return field;
    }

    private static SchemaField email(String key, String label, boolean required) {
        return base(key, label, FieldType.EMAIL, required);
    }

    private static SchemaField phone(String key, String label, boolean required) {
        return base(key, label, FieldType.PHONE, required);
    }

    private static SchemaField date(String key, String label, boolean required) {
        return base(key, label, FieldType.DATE, required);
    }

    private static SchemaField number(String key, String label, boolean required, Double minValue, Double maxValue) {
        SchemaField field = base(key, label, FieldType.NUMBER, required);
        field.setMinValue(minValue);
        field.setMaxValue(maxValue);
        return field;
    }

    private static SchemaField select(String key, String label, boolean required, String... options) {
        SchemaField field = base(key, label, FieldType.SELECT, required);
        field.setOptions(List.of(options));
        return field;
    }

    private static SchemaField vehicleTypeSelect() {
        SchemaField field = select(VehicleTypeOptionsConstants.VEHICLE_TYPE_FIELD_KEY, "Vehicle Type", true,
                "CAB_ECONOMY", "CAB_PREMIUM", "AUTO", "BIKE");
        field.setOptionsSource(VehicleTypeOptionsConstants.OPTIONS_SOURCE_VEHICLE_TYPES);
        return field;
    }

    private static SchemaField checkbox(String key, String label, boolean required) {
        return base(key, label, FieldType.CHECKBOX, required);
    }

    /**
     * A DOCUMENT field naming a Rider_DMS prebuilt document type. The category is the type's own, because DMS refuses an
     * upload that names a type under another category. Changing the category here never touches stored submissions: each
     * one stays pinned to the schema version it was created on, and a stored file is read back by its DMS id.
     */
    private static SchemaField document(String key, String label, boolean required, String documentCategory,
                                        String documentType) {
        SchemaField field = base(key, label, FieldType.DOCUMENT, required);
        field.setDocumentCategory(documentCategory);
        field.setDocumentType(documentType);
        return field;
    }

    /** A driver-form DOCUMENT field: every prebuilt driver type is in the driver-documents category. */
    private static SchemaField driverDocument(String key, String label, boolean required, String documentType) {
        return document(key, label, required, DmsConstants.DRIVER_DOCUMENTS_CATEGORY, documentType);
    }
}
