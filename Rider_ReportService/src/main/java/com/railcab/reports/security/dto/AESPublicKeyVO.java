package com.railcab.reports.security.dto;

import java.io.Serializable;

import lombok.Data;

@Data
public class AESPublicKeyVO implements Serializable {

	private static final long serialVersionUID = 1406273810649999892L;
	
	private String aesKey;
	private String key_index;

}
