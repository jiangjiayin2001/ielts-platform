package com.ielts.platform.business.asset.domain;

/** Allowed kinds of uploaded assets. Files of any other kind are rejected with 400. */
public enum AssetKind {
    AUDIO,
    IMAGE,
    PDF
}
