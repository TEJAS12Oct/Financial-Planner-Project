package com.tejas.financialplanner.dto.request;

/**
 * A child's details. Name and date of birth are personal data and must never
 * be logged. {@code age} is derived from the date of birth, never accepted as input.
 */
public record ChildDetail(int index, String name, String dob, int age) {

    public ChildDetail {
        name = name == null ? "" : name;
        dob = dob == null ? "" : dob;
    }

    @Override
    public String toString() {
        return "ChildDetail[index=" + index + ", name=****, dob=****, age=" + age + "]";
    }
}
