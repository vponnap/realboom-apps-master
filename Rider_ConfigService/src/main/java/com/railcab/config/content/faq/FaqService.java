package com.railcab.config.content.faq;

import com.railcab.config.content.ContentConstants;
import java.util.List;

import org.springframework.stereotype.Service;

import com.railcab.config.common.ConfigException;
import com.railcab.config.security.TenantAccess;
import org.springframework.http.HttpStatus;
import com.railcab.config.common.PageResult;
import com.railcab.config.content.ContentSupport;
import com.railcab.config.content.faq.FaqDtos.FaqRequest;
import com.railcab.config.content.faq.FaqDtos.FaqView;
import com.railcab.config.content.faq.FaqDtos.PublicFaq;

/** FAQ content: immediate (LOW risk), stamped with who created and last changed it, no maker-checker. */
@Service
public class FaqService {

    /** Language served when the app sends none. */

    private final ConfigFaqRepository faqs;

    public FaqService(ConfigFaqRepository faqs) {
        this.faqs = faqs;
    }

    public PageResult<FaqView> list(String q, String audience, String cityCode, String language, Boolean active,
                                    int page, int size) {
        FaqFilter filter = new FaqFilter(q, audience == null ? null : ContentSupport.audience(audience),
                ContentSupport.city(cityCode), ContentSupport.language(language), active);
        PageResult<ConfigFaq> r = faqs.search(filter, page, size);
        return new PageResult<>(r.content().stream().map(FaqView::of).toList(), r.totalElements(), r.totalPages(),
                r.size(), r.number(), r.numberOfElements(), r.first(), r.last(), r.empty());
    }

    public FaqView get(Long id) {
        return FaqView.of(require(id));
    }

    public FaqView create(FaqRequest request, String actor) {
        ConfigFaq faq = new ConfigFaq();
        faq.setTenantId(TenantAccess.stamp());
        fill(faq, request);
        faq.setCreatedBy(actor);
        faq.setUpdatedBy(actor);
        return FaqView.of(faqs.save(faq));
    }

    public FaqView update(Long id, FaqRequest request, String actor) {
        ConfigFaq faq = requireWritable(id);
        fill(faq, request);
        faq.setUpdatedBy(actor);
        return FaqView.of(faqs.save(faq));
    }

    public void delete(Long id) {
        requireWritable(id);
        faqs.deleteById(id);
    }

    /** What the apps see: active FAQs for the audience, language (default en) and city. */
    public List<PublicFaq> visible(String audience, String cityCode, String language) {
        String lang = ContentSupport.language(language);
        return faqs.findVisible(audience == null || audience.isBlank() ? null : ContentSupport.audience(audience),
                ContentSupport.city(cityCode), lang == null ? ContentConstants.DEFAULT_LANGUAGE : lang).stream().map(PublicFaq::of).toList();
    }

    private void fill(ConfigFaq f, FaqRequest r) {
        f.setQuestion(r.question().trim());
        f.setAnswer(r.answer().trim());
        f.setAudience(ContentSupport.audience(r.audience()));
        String lang = ContentSupport.language(r.language());
        f.setLanguage(lang == null ? ContentConstants.DEFAULT_LANGUAGE : lang);
        f.setCityCode(ContentSupport.city(r.cityCode()));
        f.setDisplayOrder(r.displayOrder() == null ? 0 : r.displayOrder());
        f.setActive(r.active() == null || r.active());
    }

    /** A FAQ the caller may read: its organization's or a shared one; another organization's looks absent. */
    private ConfigFaq require(Long id) {
        return faqs.findById(id).filter(f -> TenantAccess.canRead(f.getTenantId()))
                .orElseThrow(() -> ConfigException.notFound("FAQ not found"));
    }

    /** A FAQ the caller may change: an organization its own, a caller without one only the shared ones. */
    private ConfigFaq requireWritable(Long id) {
        ConfigFaq faq = require(id);
        if (!TenantAccess.canWrite(faq.getTenantId())) {
            throw new ConfigException("This FAQ belongs to a different scope and cannot be changed here", HttpStatus.FORBIDDEN);
        }
        return faq;
    }
}
