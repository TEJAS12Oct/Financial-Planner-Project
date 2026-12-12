package com.tejas.financialplanner.validation;

import com.tejas.financialplanner.util.TextHelper;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** The goals a customer can choose, with their allowed timelines. */
public final class GoalCatalog {

    /** A goal's fixed label, type and timeline range (months for instant goals, years otherwise). */
    public record GoalDefinition(String key, String label, String type,
                                 int minMonths, int maxMonths, int minYears, int maxYears) {

        static GoalDefinition instant(String key, String label) {
            return new GoalDefinition(key, label, "instant", 6, 12, 0, 0);
        }

        static GoalDefinition yearly(String key, String label, String type, int minYears, int maxYears) {
            return new GoalDefinition(key, label, type, 0, 0, minYears, maxYears);
        }
    }

    private static final Map<String, GoalDefinition> DEFINITIONS = Stream.of(
                    GoalDefinition.instant("iphone", "Phone"),
                    GoalDefinition.instant("playstation", "PlayStation"),
                    GoalDefinition.instant("bike", "Bike"),
                    GoalDefinition.instant("tv", "TV"),
                    GoalDefinition.instant("fridge", "Fridge"),
                    GoalDefinition.instant("washing_machine", "Washing Machine"),
                    GoalDefinition.instant("vacation", "Vacation Plan"),
                    GoalDefinition.instant("others", "Others"),
                    GoalDefinition.yearly("higher_education", "Higher Education", "short", 1, 5),
                    GoalDefinition.yearly("home_purchase", "Home Purchase / Home Upgrade", "short", 1, 5),
                    GoalDefinition.yearly("car_purchase", "Car Purchase", "short", 1, 5),
                    GoalDefinition.yearly("own_marriage", "Own Marriage Planning", "short", 1, 5),
                    GoalDefinition.yearly("retirement", "Retirement Planning", "long", 20, 25),
                    GoalDefinition.yearly("wealth", "Wealth Creation", "long", 20, 25))
            .collect(Collectors.toUnmodifiableMap(GoalDefinition::key, Function.identity()));

    private GoalCatalog() {
    }

    /** Looks a goal up by key, ignoring case and surrounding spaces. */
    public static Optional<GoalDefinition> find(String key) {
        return Optional.ofNullable(DEFINITIONS.get(TextHelper.lowerTrim(key)));
    }

    /** Sorted keys of every goal of the given type, for error messages. */
    public static List<String> keysOfType(String type) {
        String normalized = TextHelper.lowerTrim(type);
        return DEFINITIONS.values().stream()
                .filter(definition -> definition.type().equals(normalized))
                .map(GoalDefinition::key)
                .sorted()
                .toList();
    }
}
