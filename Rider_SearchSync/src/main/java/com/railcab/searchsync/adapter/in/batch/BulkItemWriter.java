package com.railcab.searchsync.adapter.in.batch;

import com.railcab.searchsync.application.sync.BoundedBulkSender;
import com.railcab.searchsync.application.sync.RunContext;
import com.railcab.searchsync.domain.index.BulkAction;
import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.batch.infrastructure.item.Chunk;
import org.springframework.batch.infrastructure.item.ItemWriter;

/** Writes a chunk through the byte-bounded sender; in a dry run it only counts. */
public final class BulkItemWriter implements ItemWriter<BulkAction> {

    private static final Logger LOG = LoggerFactory.getLogger(BulkItemWriter.class);

    private final BoundedBulkSender sender;
    private final RunContext run;

    public BulkItemWriter(BoundedBulkSender sender, RunContext run) {
        this.sender = sender;
        this.run = run;
    }

    @Override
    public void write(Chunk<? extends BulkAction> chunk) {
        if (run.options().dryRun()) {
            LOG.debug("dry run: would write {} documents", chunk.size());
            return;
        }
        List<BulkAction> actions = new ArrayList<>(chunk.getItems());
        run.onWritten(sender.send(actions));
    }
}
