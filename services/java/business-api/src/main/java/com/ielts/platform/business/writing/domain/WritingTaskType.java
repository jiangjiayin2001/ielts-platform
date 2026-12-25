package com.ielts.platform.business.writing.domain;

/** IELTS Writing task type: Task 1 (report / letter) or Task 2 (essay). */
public enum WritingTaskType {
    TASK1,
    TASK2;

    /** Minimum recommended word count of the task. */
    public int recommendedWords() {
        return this == TASK1 ? 150 : 250;
    }
}
