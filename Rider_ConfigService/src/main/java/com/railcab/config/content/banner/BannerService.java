package com.railcab.config.content.banner;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

import org.springframework.stereotype.Service;

import com.railcab.config.common.ConfigException;
import com.railcab.config.security.TenantAccess;
import org.springframework.http.HttpStatus;
import com.railcab.config.common.PageResult;
import com.railcab.config.content.ContentSupport;
import com.railcab.config.content.banner.BannerDtos.BannerRequest;
import com.railcab.config.content.banner.BannerDtos.BannerView;
import com.railcab.config.content.banner.BannerDtos.PublicBanner;

/** Banner content: immediate (LOW risk), stamped with who created and last changed it, no maker-checker. */
@Service
public class BannerService {

    private final ConfigBannerRepository banners;
    private final Clock clock;

    public BannerService(ConfigBannerRepository banners, Clock clock) {
        this.banners = banners;
        this.clock = clock;
    }

    public PageResult<BannerView> list(String q, String audience, String cityCode, String language, Boolean active,
                                       int page, int size) {
        BannerFilter filter = new BannerFilter(q, audience == null ? null : ContentSupport.audience(audience),
                ContentSupport.city(cityCode), ContentSupport.language(language), active);
        PageResult<ConfigBanner> result = banners.search(filter, page, size);
        return map(result);
    }

    public BannerView get(Long id) {
        return BannerView.of(require(id));
    }

    public BannerView create(BannerRequest request, String actor) {
        ConfigBanner banner = new ConfigBanner();
        banner.setTenantId(TenantAccess.stamp());
        fill(banner, request);
        banner.setCreatedBy(actor);
        banner.setUpdatedBy(actor);
        return BannerView.of(banners.save(banner));
    }

    public BannerView update(Long id, BannerRequest request, String actor) {
        ConfigBanner banner = requireWritable(id);
        fill(banner, request);
        banner.setUpdatedBy(actor);
        return BannerView.of(banners.save(banner));
    }

    public void delete(Long id) {
        requireWritable(id);
        banners.deleteById(id);
    }

    /** What the apps see: active, in their date range, for the audience, city and language. */
    public List<PublicBanner> visible(String audience, String cityCode, String language) {
        return banners.findVisible(audience == null || audience.isBlank() ? null : ContentSupport.audience(audience),
                ContentSupport.city(cityCode), ContentSupport.language(language), clock.instant())
                .stream().map(PublicBanner::of).toList();
    }

    private void fill(ConfigBanner b, BannerRequest r) {
        Instant starts = ContentSupport.instant(r.startsAt(), "startsAt");
        Instant ends = ContentSupport.instant(r.endsAt(), "endsAt");
        if (starts != null && ends != null && !ends.isAfter(starts)) {
            throw new ConfigException("endsAt must be after startsAt");
        }
        b.setTitle(r.title().trim());
        b.setImageUrl(ContentSupport.url(r.imageUrl(), "imageUrl", true));
        b.setLinkUrl(ContentSupport.url(r.linkUrl(), "linkUrl", false));
        b.setAudience(ContentSupport.audience(r.audience()));
        b.setCityCode(ContentSupport.city(r.cityCode()));
        b.setLanguage(ContentSupport.language(r.language()));
        b.setStartsAt(starts);
        b.setEndsAt(ends);
        b.setDisplayOrder(r.displayOrder() == null ? 0 : r.displayOrder());
        b.setActive(r.active() == null || r.active());
    }

    /** A banner the caller may read: its organization's or a shared one; another organization's looks absent. */
    private ConfigBanner require(Long id) {
        return banners.findById(id).filter(b -> TenantAccess.canRead(b.getTenantId()))
                .orElseThrow(() -> ConfigException.notFound("Banner not found"));
    }

    /** A banner the caller may change: an organization its own, a caller without one only the shared ones. */
    private ConfigBanner requireWritable(Long id) {
        ConfigBanner banner = require(id);
        if (!TenantAccess.canWrite(banner.getTenantId())) {
            throw new ConfigException("This banner belongs to a different scope and cannot be changed here", HttpStatus.FORBIDDEN);
        }
        return banner;
    }

    private static PageResult<BannerView> map(PageResult<ConfigBanner> r) {
        return new PageResult<>(r.content().stream().map(BannerView::of).toList(), r.totalElements(), r.totalPages(),
                r.size(), r.number(), r.numberOfElements(), r.first(), r.last(), r.empty());
    }
}
