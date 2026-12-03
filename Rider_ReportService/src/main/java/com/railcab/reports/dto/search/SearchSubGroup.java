package com.railcab.reports.dto.search;

import java.util.List;

import com.railcab.reports.constants.EnumHelper.CriteriaType;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class SearchSubGroup {
	private List<FieldSearchCriteria> group;
	private CriteriaType criteria1; // 0 for AND, 1 for OR
}
