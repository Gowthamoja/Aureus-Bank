
package org.bank.bms.fraud.entity;

/**
 * Represents the risk score outcome determined by the Fraud Detection Engine.
 */
public enum FraudStatus {

    /**
     * Low Risk (0 - 30 points):
     * Transaction proceeds normally.
     */
    PASS,

    /**
     * Medium Risk (31 - 60 points):
     * Transaction proceeds normally but is flagged for risk monitoring.
     */
    REVIEW,

    /**
     * High Risk (61 - 100 points):
     * Transaction is held pending bank staff/manager approval.
     */
    HOLD,

    /**
     * Critical Risk (above 100 points):
     * Transaction is immediately blocked.
     */
    BLOCK
}
