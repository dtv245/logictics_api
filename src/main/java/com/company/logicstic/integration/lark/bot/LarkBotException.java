package com.company.logicstic.integration.lark.bot;

/** A message Lark did not accept. Carries a short code only, never provider text or addresses. */
public class LarkBotException extends RuntimeException {

    public enum Reason {
        /** This person or group cannot be reached by the bot; another channel may work. */
        UNREACHABLE,
        /** Rate limit, expired token or outage; the same message may succeed later. */
        RETRY,
        /** Lark refused the message itself; repeating it cannot help. */
        REJECTED
    }

    private final Reason reason;
    private final String code;

    public LarkBotException(Reason reason, String code) {
        super("Lark message not delivered: " + code);
        this.reason = reason;
        this.code = code;
    }

    public Reason reason() {
        return reason;
    }

    public String code() {
        return code;
    }
}
