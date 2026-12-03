package com.railcab.searchsync.adapter.out.elasticsearch;

import java.time.Instant;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.TypeAlias;
import org.springframework.data.elasticsearch.annotations.Document;
import org.springframework.data.elasticsearch.annotations.Field;
import org.springframework.data.elasticsearch.annotations.FieldType;
import org.springframework.data.elasticsearch.annotations.InnerField;
import org.springframework.data.elasticsearch.annotations.MultiField;

/**
 * How a document is stored in Elasticsearch: a verbatim copy of the field list and annotations of Rider_SearchAPI's
 * {@code ElasticsearchDocument}, so that the same Spring Data converter produces the same JSON and the same index mapping.
 * {@code SearchApiContractTest} compares this class with the SearchAPI source in the monorepo and fails on any drift. The
 * fields are set through {@link StoredDocumentMapper}; do not add logic here.
 *
 * <p>The converter also writes a {@code _class} type hint into every stored document. SearchAPI writes the fully qualified
 * name of its own class there, so this class carries that name as its {@link TypeAlias}: the stored documents are then
 * identical, and SearchAPI reads them back as its own type.
 */
@TypeAlias(ElasticsearchStoredDocument.SEARCH_API_CLASS)
@Document(indexName = "railcab-search")
@SuppressWarnings({"unused", "java:S116"})
public class ElasticsearchStoredDocument {

    /** The class name Rider_SearchAPI's converter writes into {@code _class}. */
    static final String SEARCH_API_CLASS = "com.railcab.search.provider.elasticsearch.ElasticsearchDocument";

    /** Composite id: "{model}:{modelKey}". */
    @Id
    private String id;

    @Field(type = FieldType.Keyword)
    private String model;

    /** The id of the owning entity in its source-of-truth service. */
    @Field(type = FieldType.Keyword)
    private String modelKey;

    /** Optional partition key (e.g. vendorId/customerId) for scoping search results. */
    @Field(type = FieldType.Keyword)
    private String ownerKey;

    /** Owning organization id, separate from model-specific user/owner partition keys. */
    @Field(type = FieldType.Keyword)
    private String tenantId;

    @MultiField(mainField = @Field(type = FieldType.Text), otherFields = @InnerField(suffix = "keyword", type = FieldType.Keyword))
    private String text1;
    @MultiField(mainField = @Field(type = FieldType.Text), otherFields = @InnerField(suffix = "keyword", type = FieldType.Keyword))
    private String text2;
    @MultiField(mainField = @Field(type = FieldType.Text), otherFields = @InnerField(suffix = "keyword", type = FieldType.Keyword))
    private String text3;
    @MultiField(mainField = @Field(type = FieldType.Text), otherFields = @InnerField(suffix = "keyword", type = FieldType.Keyword))
    private String text4;
    @MultiField(mainField = @Field(type = FieldType.Text), otherFields = @InnerField(suffix = "keyword", type = FieldType.Keyword))
    private String text5;
    @MultiField(mainField = @Field(type = FieldType.Text), otherFields = @InnerField(suffix = "keyword", type = FieldType.Keyword))
    private String text6;
    @MultiField(mainField = @Field(type = FieldType.Text), otherFields = @InnerField(suffix = "keyword", type = FieldType.Keyword))
    private String text7;
    @MultiField(mainField = @Field(type = FieldType.Text), otherFields = @InnerField(suffix = "keyword", type = FieldType.Keyword))
    private String text8;
    @MultiField(mainField = @Field(type = FieldType.Text), otherFields = @InnerField(suffix = "keyword", type = FieldType.Keyword))
    private String text9;
    @MultiField(mainField = @Field(type = FieldType.Text), otherFields = @InnerField(suffix = "keyword", type = FieldType.Keyword))
    private String text10;
    @MultiField(mainField = @Field(type = FieldType.Text), otherFields = @InnerField(suffix = "keyword", type = FieldType.Keyword))
    private String text11;
    @MultiField(mainField = @Field(type = FieldType.Text), otherFields = @InnerField(suffix = "keyword", type = FieldType.Keyword))
    private String text12;
    @MultiField(mainField = @Field(type = FieldType.Text), otherFields = @InnerField(suffix = "keyword", type = FieldType.Keyword))
    private String text13;
    @MultiField(mainField = @Field(type = FieldType.Text), otherFields = @InnerField(suffix = "keyword", type = FieldType.Keyword))
    private String text14;
    @MultiField(mainField = @Field(type = FieldType.Text), otherFields = @InnerField(suffix = "keyword", type = FieldType.Keyword))
    private String text15;

    @Field(type = FieldType.Double)
    private Double amount1;
    @Field(type = FieldType.Double)
    private Double amount2;
    @Field(type = FieldType.Double)
    private Double amount3;
    @Field(type = FieldType.Double)
    private Double amount4;
    @Field(type = FieldType.Double)
    private Double amount5;

    @Field(type = FieldType.Long)
    private Long number1;
    @Field(type = FieldType.Long)
    private Long number2;
    @Field(type = FieldType.Long)
    private Long number3;
    @Field(type = FieldType.Long)
    private Long number4;
    @Field(type = FieldType.Long)
    private Long number5;

    @Field(type = FieldType.Date)
    private Instant date1;
    @Field(type = FieldType.Date)
    private Instant date2;
    @Field(type = FieldType.Date)
    private Instant date3;
    @Field(type = FieldType.Date)
    private Instant date4;
    @Field(type = FieldType.Date)
    private Instant date5;

    @Field(type = FieldType.Date)
    private Instant datetime1;
    @Field(type = FieldType.Date)
    private Instant datetime2;
    @Field(type = FieldType.Date)
    private Instant datetime3;
    @Field(type = FieldType.Date)
    private Instant datetime4;
    @Field(type = FieldType.Date)
    private Instant datetime5;

    @Field(type = FieldType.Date)
    private Instant createdAt;
    @Field(type = FieldType.Date)
    private Instant updatedAt;
}
