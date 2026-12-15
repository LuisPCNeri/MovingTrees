package pt.ua.MovingTree.services;

import pt.ua.MovingTree.exceptions.InvalidPagingException;

public final class Paging {
    public static final int MAX_PAGE_SIZE = 100;

    private Paging() {
    }

    public static void validate(int page, int size) {
        if (page < 0) {
            throw new InvalidPagingException("page must be greater than or equal to 0");
        }
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new InvalidPagingException("size must be between 1 and " + MAX_PAGE_SIZE);
        }
    }
}
