package com.hpcl.fs.training.domain;

/** Identifiers are UUID strings so the schema works unchanged on H2 and Oracle. */
public final class Ids {
    private Ids() {
    }

    public static String newId() {
        return java.util.UUID.randomUUID().toString();
    }
}
