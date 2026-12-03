package com.railcab.config.qa.adapter.out.jpa;

/** Closed projection: only the three columns the filter bars need. */
public interface QaFacetView {

    String getModule();

    String getSubModule();

    String getEnvironment();
}
