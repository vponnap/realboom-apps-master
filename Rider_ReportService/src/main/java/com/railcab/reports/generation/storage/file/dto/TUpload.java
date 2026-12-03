package com.railcab.reports.generation.storage.file.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.railcab.reports.constants.EnumHelper;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.mongodb.core.mapping.Field;

import java.beans.Transient;
import java.io.Serializable;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class TUpload implements Serializable {

    @JsonIgnore
    private static final long serialVersionUID = -1776250395676463050L;

    @Field("i1")
    private String name;

    @Field("i2")
    private String fileType;

    @Field("i3")
    @JsonIgnore
    private long size;

    @Field("i4")
    private String location;

    @Field("i5")
    private String title;

    @Field("i6")
    private String prefixFolder;

    private String base64EncodedData;

    @Field("i8")
    private String modelKey;

    @Field("i9")
    private EnumHelper.FileRetentionPolicyEnum retentionPolicy;
}
