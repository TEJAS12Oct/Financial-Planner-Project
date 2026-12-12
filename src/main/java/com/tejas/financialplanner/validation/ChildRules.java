package com.tejas.financialplanner.validation;

import com.tejas.financialplanner.exception.ValidationException;
import com.tejas.financialplanner.dto.request.ChildDetail;
import com.tejas.financialplanner.util.DateHelper;
import com.tejas.financialplanner.util.TextHelper;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

/** Child-detail rules. */
final class ChildRules {

    static final Pattern NAME = Pattern.compile("^[A-Za-z][A-Za-z .'-]*$");
    private static final int MAX_CHILD_AGE = 25;
    private static final int MIN_PARENT_GAP_YEARS = 18;
    private static final int MAX_NAME_BYTES = 100;

    private ChildRules() {
    }

    /**
     * Child details are optional. Once any are given, there must be exactly
     * one complete name and date of birth per child, and each parent must be
     * at least 18 years older than the child.
     */
    static void validate(List<ChildDetail> children, long childrenCount, int customerAge, String maritalStatus,
                         int spouseAge, LocalDate today) throws ValidationException {
        int provided = 0;
        for (ChildDetail child : children) {
            requireIndexInRange(child, childrenCount);
            if (!TextHelper.isBlank(child.name()) || !TextHelper.isBlank(child.dob()) || child.age() != 0) {
                provided++;
            }
        }
        if (provided == 0) {
            return;
        }
        if (provided != childrenCount) {
            throw new ValidationException("children_count is " + childrenCount + " but " + provided
                    + " child detail(s) were provided; provide exactly one name and DOB for each child");
        }

        boolean married = "married".equalsIgnoreCase(TextHelper.trim(maritalStatus));
        Set<Integer> seen = new HashSet<>();
        for (ChildDetail child : children) {
            requireIndexInRange(child, childrenCount);
            int index = child.index();
            if (!seen.add(index)) {
                throw new ValidationException("child_" + index + " details are duplicated");
            }
            int childAge = validateNameAndAge(child, childrenCount, today);
            if (customerAge - childAge < MIN_PARENT_GAP_YEARS) {
                throw new ValidationException("child_" + index
                        + "_dob is invalid; customer age must be at least 18 years greater than child age");
            }
            if (married && spouseAge - childAge < MIN_PARENT_GAP_YEARS) {
                throw new ValidationException("child_" + index
                        + "_dob is invalid; spouse age must be at least 18 years greater than child age");
            }
        }
    }

    private static int validateNameAndAge(ChildDetail child, long childrenCount, LocalDate today)
            throws ValidationException {
        int index = child.index();
        String name = TextHelper.trim(child.name());
        String dobText = TextHelper.trim(child.dob());
        if (name.isEmpty() || dobText.isEmpty()) {
            throw new ValidationException("child_" + index + "_name and child_" + index
                    + "_dob are both required when children_count is " + childrenCount);
        }
        if (TextHelper.byteLength(name) > MAX_NAME_BYTES || !NAME.matcher(name).matches()) {
            throw new ValidationException("child_" + index + "_name must be a valid name up to 100 characters");
        }
        Optional<LocalDate> dob = DateHelper.parseDdMmYyyy(dobText);
        if (dob.isEmpty()) {
            throw new ValidationException("child_" + index + "_dob must be in DD/MM/YYYY format");
        }
        if (dob.get().isAfter(today)) {
            throw new ValidationException("child_" + index + "_dob cannot be a future date");
        }
        int age = DateHelper.ageOn(dob.get(), today);
        if (age < 0 || age > MAX_CHILD_AGE) {
            throw new ValidationException("child age calculated from child_" + index
                    + "_dob must be between 0 and 25 years");
        }
        return age;
    }

    private static void requireIndexInRange(ChildDetail child, long childrenCount) throws ValidationException {
        if (child.index() < 1 || child.index() > childrenCount) {
            throw new ValidationException("child_" + child.index() + " details cannot be provided when children_count is "
                    + childrenCount);
        }
    }
}
