package com.ieltspath.user.domain.vo;

/** Why an administrator locked an account. Written to the security log; the locked person may read it after unlocking. */
public enum LockReason {
    SPAM,
    ABUSE,
    SECURITY,
    USER_REQUEST,
    OTHER
}
