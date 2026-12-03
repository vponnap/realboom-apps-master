 package com.railcab.reports.datasources.mongo.config;

import lombok.AllArgsConstructor;

@AllArgsConstructor
public class Timeouts {
	public final int connectMs;
	public final int socketMs;
	public final int serverSelectMs;
}
