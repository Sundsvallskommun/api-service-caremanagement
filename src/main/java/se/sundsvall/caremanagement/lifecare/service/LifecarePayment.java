package se.sundsvall.caremanagement.lifecare.service;

public record LifecarePayment(String id, Integer serviceId, String concernedMonth, String payDate) {
}
