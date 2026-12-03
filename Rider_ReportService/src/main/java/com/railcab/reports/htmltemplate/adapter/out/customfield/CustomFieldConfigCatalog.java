package com.railcab.reports.htmltemplate.adapter.out.customfield;

import java.util.ArrayList;
import java.util.List;

import org.springframework.util.StringUtils;

import com.railcab.reports.htmltemplate.domain.CustomFieldCatalog;
import com.railcab.reports.setup.customfield.dto.CustomFieldConfigData;
import com.railcab.reports.setup.customfield.dto.FieldMeta;
import com.railcab.reports.setup.customfield.model.CustomFieldConfig;
import com.railcab.reports.setup.customfield.repository.CustomFieldConfigRepository;


/**
 * {@link CustomFieldCatalog} on the custom-field configuration store (organization-scoped like every other store
 * read). Uses the product's active, latest configuration; inactive source collections are skipped.
 */
public class CustomFieldConfigCatalog implements CustomFieldCatalog {

    private final CustomFieldConfigRepository repository;

    public CustomFieldConfigCatalog(CustomFieldConfigRepository repository) {
        this.repository = repository;
    }

    @Override
    public List<CustomField> fieldsOf(String productName) {
        if (!StringUtils.hasText(productName)) {
            return List.of();
        }
        CustomFieldConfig config = repository.findByProductNameActiveLatest(productName).orElse(null);
        if (config == null || config.getCustomFieldConfigData() == null) {
            return List.of();
        }
        List<CustomField> fields = new ArrayList<>();
        for (CustomFieldConfigData data : config.getCustomFieldConfigData()) {
            if (data == null || Boolean.FALSE.equals(data.getActive()) || data.getFields() == null) {
                continue;
            }
            for (FieldMeta meta : data.getFields()) {
                if (meta != null && StringUtils.hasText(meta.getFieldName())) {
                    fields.add(new CustomField(meta.getFieldName(),
                            StringUtils.hasText(meta.getHeaderName()) ? meta.getHeaderName() : meta.getFieldName(),
                            meta.getDataType() == null ? "" : meta.getDataType().name(),
                            Boolean.TRUE.equals(meta.getSensitive())));
                }
            }
        }
        return fields;
    }
}
