package com.railcab.reports.dto.search;

import javax.validation.Valid;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class NestedSearchRequest {
	@Valid
    private SearchGroup group;
}
