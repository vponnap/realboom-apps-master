package com.railcab.reports.notification.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonPropertyDescription;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jdk8.Jdk8Module;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.fasterxml.jackson.module.paramnames.ParameterNamesModule;
import com.railcab.reports.constants.EnumHelper;
import com.railcab.reports.generation.storage.file.dto.TUpload;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;

import java.io.Serializable;
import java.util.ArrayList;

@Data
@AllArgsConstructor
@Slf4j
public class CommunicationReqVO implements Serializable {

    @JsonPropertyDescription("This denotes the Id of the Communication record is about to be used")
    private String communicationId;

    @JsonPropertyDescription("The event responsible for the triggering of the Communication, would be saved here")
    private EnumHelper.CommunicationEventEnum event;

    @JsonPropertyDescription("Each object used for their respective communication would be set in here")
    private Object object;

    @JsonPropertyDescription("List of To Email")
    private ArrayList<String> toEmails;

    @JsonPropertyDescription("List of CC Email")
    private ArrayList<String> ccEmails;

    @JsonPropertyDescription("List of BCC Email")
    private ArrayList<String> bccEmails;

    @JsonPropertyDescription("It hold communication type")
    private EnumHelper.InternalExternalEnum communicationType;

    private ArrayList<TUpload> attachmentsFiles;

    private Boolean isEmailEnabledAtMerchant;


    @JsonIgnore
    public String getJson() {
        ObjectMapper objectMapper = new ObjectMapper().registerModule(new ParameterNamesModule())
                .registerModule(new Jdk8Module()).registerModule(new JavaTimeModule());
        objectMapper.setSerializationInclusion(JsonInclude.Include.NON_NULL);
        try {
            return objectMapper.writeValueAsString(this);
        } catch (JsonProcessingException e) {
            log.error("Exception ", e);
        }
        return null;
    }
}
