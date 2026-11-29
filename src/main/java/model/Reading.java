package model;

import java.time.LocalDate;
import java.time.LocalDateTime;

public class Reading {
    private int id;
    private int meterId;
    private LocalDate readingDate;
    private double value;
    private LocalDateTime recordedAt;
    private String note;

    public Reading() {
    }

    public Reading(int id, int meterId, LocalDate readingDate, double value, LocalDateTime recordedAt, String note) {
        this.id = id;
        this.meterId = meterId;
        this.readingDate = readingDate;
        this.value = value;
        this.recordedAt = recordedAt;
        this.note = note;
    }

    public int getId() {
        return id;
    }

    public void setId(int id) {
        this.id = id;
    }

    public int getMeterId() {
        return meterId;
    }

    public void setMeterId(int meterId) {
        this.meterId = meterId;
    }

    public LocalDate getReadingDate() {
        return readingDate;
    }

    public void setReadingDate(LocalDate readingDate) {
        this.readingDate = readingDate;
    }

    public double getValue() {
        return value;
    }

    public void setValue(double value) {
        this.value = value;
    }

    public LocalDateTime getRecordedAt() {
        return recordedAt;
    }

    public void setRecordedAt(LocalDateTime recordedAt) {
        this.recordedAt = recordedAt;
    }

    public String getNote() {
        return note;
    }

    public void setNote(String note) {
        this.note = note;
    }

    @Override
    public String toString() {
        return readingDate + ": " + value;
    }
}