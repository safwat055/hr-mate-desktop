package com.safwat.hr.controller.hr.entitlements.allowance;

import com.safwat.hr.controller.hr.entitlements.allowance.AllowanceDefinition.CalcType;
import com.safwat.hr.controller.hr.entitlements.allowance.AllowanceDefinition.ElementType;
// import ... OverrideEntry  ← المسار الصح محتاج تأكيد

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

public record AllowanceResultDto(
        String nationalId,
        LocalDate calculatedAt,
        List<AllowanceLineDto> allowances,
        BigDecimal totalAllowances,
        BigDecimal insurableBasic,
        BigDecimal insurableVariable,
        BigDecimal insurableCombined,
        BigDecimal totalEntitlements,
        BigDecimal totalDeductions,
        BigDecimal netAmount
) {

    public record AllowanceLineDto(
            String code,
            String nameAr,
            BigDecimal value,
            LocalDate effectiveFrom,
            Source source,
            List<OverrideEntry> overrides,
            ElementType elementType,
            CalcType calcType,              // 🆕 لازم يطابق الباك إند
            boolean subjectToInsurance,
            boolean subjectToTaxAndStamp,
            boolean inMinimumWageBase,
            boolean displayOnly,
            LocalDate activeFrom,           // 🆕 بداية استحقاق البدل للموظف (null = مفتوح)
            LocalDate activeTo              // 🆕 نهاية استحقاق البدل للموظف (null = مفتوح)
    ) {

        public AllowanceLineDto(String code, String nameAr, BigDecimal value,
                                LocalDate effectiveFrom, Source source,
                                List<OverrideEntry> overrides,
                                ElementType elementType, CalcType calcType,
                                boolean subjectToInsurance, boolean subjectToTaxAndStamp,
                                boolean inMinimumWageBase, boolean displayOnly) {
            this(code, nameAr, value, effectiveFrom, source, overrides,
                    elementType, calcType, subjectToInsurance, subjectToTaxAndStamp,
                    inMinimumWageBase, displayOnly, null, null);
        }

        public AllowanceLineDto(String code, String nameAr, BigDecimal value,
                                LocalDate effectiveFrom, Source source,
                                List<OverrideEntry> overrides) {
            this(code, nameAr, value, effectiveFrom, source, overrides,
                    ElementType.ENTITLEMENT, null, false, false, false, false);
        }

        public enum Source {AUTO, MANUAL, EXCLUDED, OUT_OF_PERIOD}
    }

    public record OverrideRequest(String allowanceCode, List<OverrideEntry> entries) {
    }

    /**
     * value == null → بدل تلقائي، و from/to (اختياريين) = فترة استحقاقه للموظف.
     * value != null → فترة يدوية بالقيمة دي.
     */
    public record AddAllowanceRequest(
            String allowanceCode, LocalDate from, LocalDate to, BigDecimal value) {
    }

    /** فترة استحقاق بدل لموظف — الاتنين null = إلغاء الفترة */
    public record WindowRequest(LocalDate from, LocalDate to) {
    }

    public record AllowanceTimelineDto(
            String nationalId, Map<LocalDate, BigDecimal> timeline) {
    }
}