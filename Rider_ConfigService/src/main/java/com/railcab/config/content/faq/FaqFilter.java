package com.railcab.config.content.faq;

/** Admin list filter for FAQs; null fields are ignored. */
public record FaqFilter(String q, String audience, String cityCode, String language, Boolean active) {
}
