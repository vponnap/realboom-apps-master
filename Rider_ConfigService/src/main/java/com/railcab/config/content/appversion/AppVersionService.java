package com.railcab.config.content.appversion;

import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Service;

import com.railcab.config.common.ConfigException;
import com.railcab.config.security.TenantAccess;
import org.springframework.http.HttpStatus;
import com.railcab.config.common.PageResult;
import com.railcab.config.content.ContentSupport;
import com.railcab.config.content.appversion.AppVersionDtos.AppVersionRequest;
import com.railcab.config.content.appversion.AppVersionDtos.AppVersionView;
import com.railcab.config.content.appversion.AppVersionDtos.PublicAppVersion;

/** App-version content: immediate (LOW risk), stamped with who created and last changed it, no maker-checker. */
@Service
public class AppVersionService {

    private final ConfigAppVersionRepository versions;

    public AppVersionService(ConfigAppVersionRepository versions) {
        this.versions = versions;
    }

    public PageResult<AppVersionView> list(String app, String platform, String cityCode, Boolean active, int page, int size) {
        AppVersionFilter filter = new AppVersionFilter(app == null || app.isBlank() ? null : ContentSupport.app(app),
                platform == null || platform.isBlank() ? null : ContentSupport.platform(platform),
                ContentSupport.city(cityCode), active);
        PageResult<ConfigAppVersion> r = versions.search(filter, page, size);
        return new PageResult<>(r.content().stream().map(AppVersionView::of).toList(), r.totalElements(), r.totalPages(),
                r.size(), r.number(), r.numberOfElements(), r.first(), r.last(), r.empty());
    }

    public AppVersionView get(Long id) {
        return AppVersionView.of(require(id));
    }

    public AppVersionView create(AppVersionRequest request, String actor) {
        ConfigAppVersion v = new ConfigAppVersion();
        v.setTenantId(TenantAccess.stamp());
        fill(v, request);
        v.setCreatedBy(actor);
        v.setUpdatedBy(actor);
        return AppVersionView.of(versions.save(v));
    }

    public AppVersionView update(Long id, AppVersionRequest request, String actor) {
        ConfigAppVersion v = requireWritable(id);
        fill(v, request);
        v.setUpdatedBy(actor);
        return AppVersionView.of(versions.save(v));
    }

    public void delete(Long id) {
        requireWritable(id);
        versions.deleteById(id);
    }

    /**
     * The version policy for an app. A row for the city wins over the all-city row. Empty when none is configured.
     *
     * @param current the version the app is running, optional
     */
    public Optional<PublicAppVersion> publicVersion(String app, String platform, String cityCode, String current) {
        String a = ContentSupport.app(app);
        String p = ContentSupport.platform(platform);
        String city = ContentSupport.city(cityCode);
        String cur = current == null || current.isBlank() ? null : ContentSupport.version(current, "current");
        String tenantId = TenantAccess.stamp();
        // Only the caller's organization's rows and the shared ones take part, never another organization's.
        List<ConfigAppVersion> rows = versions.findActive(a, p).stream()
                .filter(v -> v.getTenantId() == null || v.getTenantId().equals(tenantId)).toList();
        // Precedence: the organization's city row, its all-city row, the shared city row, the shared all-city row.
        Optional<ConfigAppVersion> chosen = firstMatch(rows, true, city)
                .or(() -> firstMatch(rows, true, null))
                .or(() -> firstMatch(rows, false, city))
                .or(() -> firstMatch(rows, false, null));
        return chosen.map(v -> {
            boolean force = v.isForceUpdate();
            Boolean available = null;
            if (cur != null) {
                boolean belowMin = ContentSupport.compareVersions(cur, v.getMinVersion()) < 0;
                boolean belowLatest = ContentSupport.compareVersions(cur, v.getLatestVersion()) < 0;
                force = belowMin || (v.isForceUpdate() && belowLatest);
                available = belowLatest;
            }
            return new PublicAppVersion(v.getApp(), v.getPlatform(), v.getMinVersion(), v.getLatestVersion(), force,
                    available, v.getMessage());
        });
    }

    /** First row owned by an organization ({@code own}) or shared, for the given city (null = the all-city row). */
    private static Optional<ConfigAppVersion> firstMatch(List<ConfigAppVersion> rows, boolean own, String city) {
        return rows.stream()
                .filter(v -> (v.getTenantId() != null) == own)
                .filter(v -> city == null ? v.getCityCode() == null : city.equals(v.getCityCode()))
                .findFirst();
    }

    private void fill(ConfigAppVersion v, AppVersionRequest r) {
        String min = ContentSupport.version(r.minVersion(), "minVersion");
        String latest = ContentSupport.version(r.latestVersion(), "latestVersion");
        if (ContentSupport.compareVersions(min, latest) > 0) {
            throw new ConfigException("minVersion cannot be higher than latestVersion");
        }
        v.setApp(ContentSupport.app(r.app()));
        v.setPlatform(ContentSupport.platform(r.platform()));
        v.setMinVersion(min);
        v.setLatestVersion(latest);
        v.setForceUpdate(r.forceUpdate() != null && r.forceUpdate());
        v.setMessage(r.message() == null || r.message().isBlank() ? null : r.message().trim());
        v.setCityCode(ContentSupport.city(r.cityCode()));
        v.setActive(r.active() == null || r.active());
    }

    /** A version policy the caller may read: its organization's or a shared one; another organization's looks absent. */
    private ConfigAppVersion require(Long id) {
        return versions.findById(id).filter(v -> TenantAccess.canRead(v.getTenantId()))
                .orElseThrow(() -> ConfigException.notFound("App version not found"));
    }

    /** A version policy the caller may change: an organization its own, a caller without one only the shared ones. */
    private ConfigAppVersion requireWritable(Long id) {
        ConfigAppVersion version = require(id);
        if (!TenantAccess.canWrite(version.getTenantId())) {
            throw new ConfigException("This app version belongs to a different scope and cannot be changed here", HttpStatus.FORBIDDEN);
        }
        return version;
    }
}
