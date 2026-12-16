package pt.ua.MovingTree.exceptions;

public class ReservationRuleViolationException extends RuntimeException {
    private final String rule;

    public ReservationRuleViolationException(String rule, String reason) {
        super(rule + " rule violated: " + reason);
        this.rule = rule;
    }

    public String getRule() {
        return rule;
    }
}
