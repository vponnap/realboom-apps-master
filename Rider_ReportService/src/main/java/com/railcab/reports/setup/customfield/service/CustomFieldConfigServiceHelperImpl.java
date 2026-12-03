package com.railcab.reports.setup.customfield.service;

import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.setup.customfield.dto.CustomFieldConfigData;
import com.railcab.reports.setup.customfield.dto.FieldMeta;
import com.railcab.reports.exceptions.ServiceOperationException;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;

@Service
public class CustomFieldConfigServiceHelperImpl {
    public static String formatInstant(Instant instant) {
        DateTimeFormatter formatter = DateTimeFormatter.ofPattern(ReportsConstants.DATE_TIME_FORMAT_DD_MM_YYYY).withZone(ZoneId.systemDefault());
        return formatter.format(instant);
    }

    //	public boolean hasMeaningfulChanges(List<CustomFieldConfigData> existing, List<CustomFieldConfigData> incoming) {
//
//		try {
//			if (existing == null && incoming == null)
//				return true;
//			if (existing == null || incoming == null)
//				return false;
//
//			ObjectMapper mapper = new ObjectMapper();
//
//			String existingJson = mapper.writeValueAsString(existing);
//			String incomingJson = mapper.writeValueAsString(incoming);
//
//			return existingJson.equals(incomingJson);
//
//		} catch (Exception e) {
//			throw new ServiceOperationException(ReportsConstants.ERR_CUSTOM_FIELD_COMPARE_FAILED, e);
//		}
//	}
    public boolean hasMeaningfulChanges(List<CustomFieldConfigData> existing, List<CustomFieldConfigData> incoming) {
        try {
            if (existing == null && incoming == null) return false;
            if (existing == null || incoming == null) return true;
            existing.forEach(e ->
                    e.getFields().sort(Comparator.comparing(FieldMeta::getFieldName))
            );
            incoming.forEach(i ->
                    i.getFields().sort(Comparator.comparing(FieldMeta::getFieldName))
            );
            existing.sort(Comparator.comparing(CustomFieldConfigData::getSourceCollection));
            incoming.sort(Comparator.comparing(CustomFieldConfigData::getSourceCollection));
            return !existing.equals(incoming);
        } catch (Exception e) {
            throw new ServiceOperationException(ReportsConstants.ERR_CUSTOM_FIELD_COMPARE_FAILED, e);
        }
    }

}
