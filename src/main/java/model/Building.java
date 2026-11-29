package model;

public class Building {
    private int id;
    private String name;
    private AreaType areaType;
    private String notes;

    public Building() {
    }

    public Building(int id, String name, AreaType areaType, String notes) {
        this.id = id;
        this.name = name;
        this.areaType = areaType;
        this.notes = notes;
    }

    public int getId() {
        return id;
    }

    public void setId(int id) {
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public AreaType getAreaType() {
        return areaType;
    }

    public void setAreaType(AreaType areaType) {
        this.areaType = areaType;
    }

    public String getNotes() {
        return notes;
    }

    public void setNotes(String notes) {
        this.notes = notes;
    }

    @Override
    public String toString() {
        return name + " (" + areaType + ")";
    }
}