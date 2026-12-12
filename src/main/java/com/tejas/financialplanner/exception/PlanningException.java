package com.tejas.financialplanner.exception;

/** The engine could not calculate a plan. The message starts with a code such as FP_GOAL_001. */
public class PlanningException extends Exception {

    public PlanningException(String message) {
        super(message);
    }
}
