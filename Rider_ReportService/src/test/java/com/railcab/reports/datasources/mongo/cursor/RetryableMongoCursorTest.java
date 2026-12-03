package com.railcab.reports.datasources.mongo.cursor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.RETURNS_SELF;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.NoSuchElementException;

import org.bson.Document;
import org.bson.conversions.Bson;
import org.bson.types.ObjectId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import com.mongodb.MongoCursorNotFoundException;
import com.mongodb.MongoServerUnavailableException;
import com.mongodb.ServerAddress;
import com.mongodb.client.FindIterable;
import com.mongodb.client.MongoCollection;
import com.mongodb.client.MongoCursor;
import com.mongodb.client.model.Filters;

class RetryableMongoCursorTest {

    private MongoCollection<Document> collection;
    private FindIterable<Document> iterable;
    private MongoCursor<Document> first;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        collection = mock(MongoCollection.class);
        iterable = mock(FindIterable.class, RETURNS_SELF);
        first = mock(MongoCursor.class);
        when(collection.find(any(Bson.class))).thenReturn(iterable);
        when(iterable.iterator()).thenReturn(first);
    }

    private RetryableMongoCursor cursor() {
        return new RetryableMongoCursor(collection, Filters.eq("a", 1), new Document("a", 1), new Document("a", 1),
                new Document("a", 1), 100);
    }

    @Test
    void iteratesAllDocumentsThenClosesItself() {
        when(first.hasNext()).thenReturn(true, true, true, false);
        when(first.next()).thenReturn(new Document("_id", new ObjectId()), new Document("_id", "not-hex"));
        RetryableMongoCursor cursor = cursor();

        assertThat(cursor.hasNext()).isTrue();
        assertThat(cursor.next()).containsKey("_id");
        assertThat(cursor.next().get("_id")).isEqualTo("not-hex");
        assertThat(cursor.hasNext()).isFalse();
        assertThatThrownBy(cursor::hasNext).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(cursor::next).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(cursor::tryNext).isInstanceOf(IllegalStateException.class);
        verify(first).close();
        assertThat(cursor.available()).isZero();
        assertThat(cursor.getServerAddress()).isNull();
    }

    @Test
    void nextWithoutMoreElementsFails() {
        when(first.hasNext()).thenReturn(false);
        assertThatThrownBy(() -> cursor().next()).isInstanceOf(NoSuchElementException.class);
    }

    @Test
    void stringIdsThatAreValidHexAreRemembered() {
        String hex = new ObjectId().toHexString();
        when(first.hasNext()).thenReturn(true);
        when(first.next()).thenReturn(new Document("_id", hex));
        assertThat(cursor().next().get("_id")).isEqualTo(hex);
    }

    @Test
    void tryNextReturnsTheDelegateValueAndTracksTheId() {
        ObjectId id = new ObjectId();
        when(first.tryNext()).thenReturn(new Document("_id", id), (Document) null);
        RetryableMongoCursor cursor = cursor();

        assertThat(cursor.tryNext().getObjectId("_id")).isEqualTo(id);
        assertThat(cursor.tryNext()).isNull();
    }

    @Test
    void aLostCursorIsRecreatedAfterTheLastSeenDocument() {
        ObjectId firstId = new ObjectId();
        @SuppressWarnings("unchecked")
        MongoCursor<Document> second = mock(MongoCursor.class);
        when(first.hasNext()).thenReturn(true);
        when(first.next()).thenReturn(new Document("_id", firstId))
                .thenThrow(new MongoCursorNotFoundException(1L, new org.bson.BsonDocument(), new ServerAddress()));
        when(iterable.iterator()).thenReturn(first, second);
        when(second.hasNext()).thenReturn(true);
        when(second.next()).thenReturn(new Document("_id", new ObjectId()));
        RetryableMongoCursor cursor = cursor();

        cursor.next();
        Document resumed = cursor.next();

        assertThat(resumed).isNotNull();
        ArgumentCaptor<Bson> filters = ArgumentCaptor.forClass(Bson.class);
        verify(collection, times(2)).find(filters.capture());
        assertThat(filters.getAllValues().get(1).toString()).contains("$gt");
        verify(first).close();
    }

    @Test
    void retriesAreBoundedAndTheLastFailureIsRethrown() {
        when(first.hasNext()).thenReturn(true);
        when(first.next()).thenThrow(new MongoServerUnavailableException("down"));
        RetryableMongoCursor cursor = cursor();

        assertThatThrownBy(cursor::next).isInstanceOf(MongoServerUnavailableException.class);
        verify(collection, times(4)).find(any(Bson.class));
    }

    @Test
    void removeIsUnsupportedAndAnOptionalHintOrProjectionMayBeAbsent() {
        RetryableMongoCursor bare = new RetryableMongoCursor(collection, new Document(), null, null, null, 10);
        assertThatThrownBy(bare::remove).isInstanceOf(UnsupportedOperationException.class);
        assertThat(bare.getServerCursor()).isNull();
        bare.close();
        assertThat(bare.available()).isZero();
    }

    @Test
    void availableAndServerAddressDelegateWhileOpen() {
        ServerAddress address = new ServerAddress("localhost", 27017);
        when(first.available()).thenReturn(7);
        when(first.getServerAddress()).thenReturn(address);
        RetryableMongoCursor cursor = cursor();
        assertThat(cursor.available()).isEqualTo(7);
        assertThat(cursor.getServerAddress()).isEqualTo(address);
    }
}
