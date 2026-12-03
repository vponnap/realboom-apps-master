package com.railcab.reports.generation.reportformats.xlsx.style;

import org.apache.poi.xssf.usermodel.XSSFCellStyle;

public record XlsxStyleBundle(XSSFCellStyle header, XSSFCellStyle body, XSSFCellStyle money, XSSFCellStyle date,
		XSSFCellStyle dateTime, XSSFCellStyle amountHeader) {
}
