package com.backbase.stream.investment;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class InvestmentArrangement {

    private String name;
    private String externalId;
    private String internalId;
    private String internalUserId;
    private String externalUserId;
    private String productTypeExternalId;
    private String currency;
    private String productPortfolioName;
    private BigDecimal initialCash;
    private BigDecimal withdrawalAmount;
    private Map<String, String> extraData;

    private UUID investmentProductId;
    private List<String> legalEntityIds;

    private List<String> members;

}