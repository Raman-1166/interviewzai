package com.hrroundtrainer.repository;

/**
 * Read-only projection with the number of questions in one category.
 */
public interface CategoryCount {

    String getCategory();

    long getCount();
}
