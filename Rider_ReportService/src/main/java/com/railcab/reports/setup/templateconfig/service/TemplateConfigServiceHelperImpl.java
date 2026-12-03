package com.railcab.reports.setup.templateconfig.service;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

import org.springframework.stereotype.Service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.setup.templateconfig.repository.TemplateConfigHistoryRepository;
import com.railcab.reports.setup.templateconfig.exception.TemplateHistoryPersistenceException;
import com.railcab.reports.setup.templateconfig.model.TemplateConfig;
import com.railcab.reports.setup.templateconfig.model.TemplateConfigHistory;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class TemplateConfigServiceHelperImpl {

	private final TemplateConfigHistoryRepository templateConfigHistoryRepository;

	public static String generate(String productName, String templateName) {

		String base = (productName + ReportsConstants.TEMPLATE_CODE_SEPARATOR + templateName).toUpperCase()
				.replaceAll(ReportsConstants.TEMPLATE_CODE_SANITIZE_REGEX, ReportsConstants.TEMPLATE_CODE_SEPARATOR)
				.replaceAll(ReportsConstants.TEMPLATE_CODE_MULTIPLE_UNDERSCORE_REGEX,
						ReportsConstants.TEMPLATE_CODE_SEPARATOR);
		String suffix = UUID.randomUUID().toString().substring(0, ReportsConstants.TEMPLATE_CODE_SUFFIX_LENGTH)
				.toUpperCase();
		return base + ReportsConstants.TEMPLATE_CODE_SEPARATOR + suffix;
	}

	public boolean isTemplateSemanticChange(TemplateConfig oldT, TemplateConfig newT) {
		return !Objects.equals(oldT.getPaperSize(), newT.getPaperSize())
				|| !Objects.equals(oldT.getOrientation(), newT.getOrientation())
				|| !Objects.equals(oldT.getFontFamily(), newT.getFontFamily())
				|| !Objects.equals(oldT.getTitleFontSize(), newT.getTitleFontSize())
				|| !Objects.equals(oldT.getHeaderFontSize(), newT.getHeaderFontSize())
				|| !Objects.equals(oldT.getBodyFontSize(), newT.getBodyFontSize())
				|| !Objects.equals(oldT.getWatermarkText(), newT.getWatermarkText())
				|| !Objects.equals(oldT.getMargins(), newT.getMargins())
				|| !Objects.equals(oldT.getHeaderBgColor(), newT.getHeaderBgColor())
				|| !Objects.equals(oldT.getRowStripColor(), newT.getRowStripColor())
				|| !Objects.equals(oldT.isShowSummary(), newT.isShowSummary())
				|| !Objects.equals(oldT.getXlsHeaderFontSize(), newT.getXlsHeaderFontSize())
				|| !Objects.equals(oldT.getXlsBodyFontSize(), newT.getXlsBodyFontSize())
				|| !Objects.equals(oldT.isFreezeHeaderRow(), newT.isFreezeHeaderRow())
				|| !Objects.equals(oldT.isIncludeTotalsRow(), newT.isIncludeTotalsRow());
	}

	public void saveTemplateHistory(TemplateConfig existing, String reason) {
		try {
			ObjectMapper mapper = JsonMapper.builder().addModule(new JavaTimeModule()).build();
			TemplateConfigHistory history = new TemplateConfigHistory();
			history.setTemplateId(existing.getId());
			history.setTemplateName(existing.getTemplateName());
			history.setVersion(existing.getVersion());
			history.setSnapshotJson(mapper.writeValueAsString(existing));
			history.setChangedBy(existing.getUpdatedBy());
			history.setChangedAt(Instant.now());
			history.setChangeReason(reason);
			templateConfigHistoryRepository.save(history);
		} catch (JsonProcessingException ex) {
			throw new TemplateHistoryPersistenceException(ReportsConstants.ERR_TEMPLATE_HISTORY_SERIALIZATION_FAILED,
					ex);
		} catch (Exception ex) {
			throw new TemplateHistoryPersistenceException(ReportsConstants.ERR_TEMPLATE_HISTORY_SAVE_FAILED, ex);
		}
	}
}
