package com.ecommerce.messaging.topology;

/** Technical messaging contract: exchange, queue and routing-key names plus message types (all schema v1). */
public final class Topology {
    private Topology() { }

    public static final String INVENTORY_COMMANDS = "inventory.commands";
    public static final String PAYMENT_COMMANDS = "payment.commands";
    public static final String EVENTS = "ecommerce.events";
    public static final String DLX = "ecommerce.dlx";

    public static final String INVENTORY_COMMAND_QUEUE = "inventory.commands.q";
    public static final String PAYMENT_COMMAND_QUEUE = "payment.commands.q";
    public static final String ORDER_EVENT_QUEUE = "order.saga.events.q";

    public static final String RK_INVENTORY_RESERVE = "inventory.reserve";
    public static final String RK_INVENTORY_COMMIT = "inventory.commit";
    public static final String RK_INVENTORY_RELEASE = "inventory.release";
    public static final String RK_PAYMENT_PROCESS = "payment.process";
    public static final String RK_PAYMENT_REFUND = "payment.refund";

    // Commands
    public static final String CMD_RESERVE_INVENTORY = "ReserveInventory";
    public static final String CMD_COMMIT_INVENTORY = "CommitInventory";
    public static final String CMD_RELEASE_INVENTORY = "ReleaseInventory";
    public static final String CMD_PROCESS_PAYMENT = "ProcessPayment";
    public static final String CMD_REFUND_PAYMENT = "RefundPayment";

    // Events (routing key == lower-case dotted form, e.g. inventory.reserved)
    public static final String EVT_INVENTORY_RESERVED = "InventoryReserved";
    public static final String EVT_INVENTORY_REJECTED = "InventoryRejected";
    public static final String EVT_INVENTORY_COMMITTED = "InventoryCommitted";
    public static final String EVT_INVENTORY_COMMIT_FAILED = "InventoryCommitFailed";
    public static final String EVT_INVENTORY_RELEASED = "InventoryReleased";
    public static final String EVT_INVENTORY_RELEASE_FAILED = "InventoryReleaseFailed";
    public static final String EVT_PAYMENT_SUCCEEDED = "PaymentSucceeded";
    public static final String EVT_PAYMENT_FAILED = "PaymentFailed";
    public static final String EVT_PAYMENT_REFUNDED = "PaymentRefunded";
    public static final String EVT_PAYMENT_REFUND_FAILED = "PaymentRefundFailed";

    public static final int SCHEMA_V1 = 1;

    public static String dlq(String queue) { return queue.replaceFirst("\\.q$", "") + ".dlq"; }
}
