package com.railcab.reports.datasources.dto;

import java.util.List;
import java.util.Map;

import org.bson.Document;

import com.mongodb.client.MongoCursor;

import lombok.Data;
import lombok.ToString;

@Data
@ToString
public class MongoDataResponse {
	
	private List<MongoCursor<Document>> multiCollectionCursor;
	private List<String> multiCollectionName;
	private MongoCursor<Document> cursor;
	private List<String> fields;
	private Object collections;
	private String collectionName;
	private Boolean connectionActive;
	private String database;
	private List<Map<String, Object>> docs;

	public List<Map<String, Object>> getDocs() {
		return docs;
	}

	public void setDocs(List<Map<String, Object>> docs) {
		this.docs = docs;
	}

	public MongoCursor<Document> getCursor() {
		return cursor;
	}

	public void setCursor(MongoCursor<Document> cursor) {
		this.cursor = cursor;
	}
}
