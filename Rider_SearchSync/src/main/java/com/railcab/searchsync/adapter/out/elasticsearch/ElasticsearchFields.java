package com.railcab.searchsync.adapter.out.elasticsearch;

/** Field names of the SearchAPI document that queries refer to; wire constants of this adapter. */
final class ElasticsearchFields {

    static final String ID = "id";
    static final String MODEL = "model";
    static final String MODEL_KEY = "modelKey";
    static final String OWNER_KEY = "ownerKey";
    static final String UPDATED_AT = "updatedAt";
    static final String ALREADY_EXISTS = "resource_already_exists_exception";
    static final String NUMBER_OF_SHARDS = "number_of_shards";
    static final String NUMBER_OF_REPLICAS = "number_of_replicas";
    /** Hits above this are not needed: a scan page is small and bounded by the caller. */
    static final int MAX_PAGE = 1000;

    private ElasticsearchFields() {
    }
}
