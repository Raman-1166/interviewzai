package com.interviewcoach.resume.domain;

public enum SkillCategory {
    LANGUAGE,
    FRAMEWORK,
    CLOUD,
    DATA,
    TOOL,
    SOFT_SKILL,
    OTHER;

    public static SkillCategory fromStringOrOther(String raw) {
        if (raw == null) {
            return OTHER;
        }
        try {
            return SkillCategory.valueOf(raw.trim().toUpperCase(java.util.Locale.ROOT));
        } catch (IllegalArgumentException ignored) {
            return OTHER;
        }
    }
}
