package com.railcab.config.content;

/** Fixed values shared by the banner, FAQ and app-version features. */
public final class ContentConstants {

    private ContentConstants() {
    }

    /** Audience used when none is given; content for it is shown to everyone. */
    public static final String AUDIENCE_ALL = "ALL";

    /** Language used for FAQs when none is given. */
    public static final String DEFAULT_LANGUAGE = "en";

    /** Entity attribute holding the audience of a banner or FAQ. */
    public static final String FIELD_AUDIENCE = "audience";

    /* Platforms an app-version policy can target. */
    public static final String PLATFORM_ANDROID = "ANDROID";
    public static final String PLATFORM_IOS = "IOS";
}
