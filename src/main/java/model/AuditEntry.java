package model;

import java.time.LocalDateTime;

public class AuditEntry {
    private int id;
    private int readingId;
    private String action;
    private Double oldValue;
    private Double newValue;
    private LocalDateTime timestamp;

    public AuditEntry() {
    }

    public AuditEntry(int id, int readingId, String action, Double oldValue, Double newValue, LocalDateTime timestamp) {
        this.id = id;
        this.readingId = readingId;
        this.action = action;
        this.oldValue = oldValue;
        this.newValue = newValue;
        this.timestamp = timestamp;
    }

    public int getId() {
        return id;
    }

    public void setId(int id) {
        this.id = id;
    }

    public int getReadingId() {
        return readingId;
    }

    public void setReadingId(int readingId) {
        this.readingId = readingId;
    }

    public String getAction() {
        return action;
    }

    public void setAction(String action) {
        this.action = action;
    }

    public Double getOldValue() {
        return oldValue;
    }

    public void setOldValue(Double oldValue) {
        this.oldValue = oldValue;
    }

    public Double getNewValue() {
        return newValue;
    }

    public void setNewValue(Double newValue) {
        this.newValue = newValue;
    }

    public LocalDateTime getTimestamp() {
        return timestamp;
    }

    public void setTimestamp(LocalDateTime timestamp) {
        this.timestamp = timestamp;
    }

    @Override
    public String toString() {
        return timestamp + " " + action + " reading#" + readingId + " (" + oldValue + " -> " + newValue + ")";
    }
}