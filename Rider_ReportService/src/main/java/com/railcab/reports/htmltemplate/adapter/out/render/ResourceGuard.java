package com.railcab.reports.htmltemplate.adapter.out.render;

import java.io.InputStream;
import java.io.Reader;
import java.util.function.BiPredicate;

import com.openhtmltopdf.extend.FSStream;
import com.openhtmltopdf.extend.FSStreamFactory;
import com.openhtmltopdf.outputdevice.helper.ExternalResourceType;
import com.railcab.reports.htmltemplate.domain.DataUriPolicy;

/**
 * Keeps the PDF engine inside the document (no SSRF, no local file reads). It is installed three ways: as the engine's
 * external-resource access control before and after URI resolution (only allowed data: images pass), and as the stream
 * factory for every protocol the engine could open (http, https, file, jar, ftp, ...), which refuses everything. Fonts
 * are handed to the engine as in-memory streams and never go through here.
 */
final class ResourceGuard implements BiPredicate<String, ExternalResourceType>, FSStreamFactory {

    /** Told about every refused resource (for logging and tests). */
    interface RefusalListener {
        void refused(String uri, String channel);
    }

    static final String CHANNEL_ACCESS_CONTROL = "access-control";
    static final String CHANNEL_STREAM = "stream";

    private final DataUriPolicy dataUriPolicy;
    private final RefusalListener listener;

    ResourceGuard(DataUriPolicy dataUriPolicy, RefusalListener listener) {
        this.dataUriPolicy = dataUriPolicy;
        this.listener = listener;
    }

    /** Access control: only allowed data: images may be used. */
    @Override
    public boolean test(String uri, ExternalResourceType type) {
        if (type == ExternalResourceType.IMAGE_RASTER && dataUriPolicy.isAllowed(uri)) {
            return true;
        }
        listener.refused(uri, CHANNEL_ACCESS_CONTROL);
        return false;
    }

    /** Stream factory: never opens anything. */
    @Override
    public FSStream getUrl(String url) {
        listener.refused(url, CHANNEL_STREAM);
        return new RefusedStream();
    }

    /** A stream that has no content (the engine treats it as an unavailable resource). */
    private static final class RefusedStream implements FSStream {
        @Override
        public InputStream getStream() {
            return null;
        }

        @Override
        public Reader getReader() {
            return null;
        }
    }
}
