package com.railcab.wallet.application;

import com.railcab.wallet.domain.WalletDomainException;
import com.railcab.wallet.domain.WalletErrorCode;
import com.railcab.wallet.domain.model.Money;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Sale request v2: both share shapes map to one checked line, and contradictory shares are refused. */
class SaleSharesTest {

    private static final BigDecimal TEN = new BigDecimal("10.00");

    @Test
    void aV1PersonShareStillGoesToTheirWallet() {
        PostingService.SaleLine line = SaleShares.line(new WalletCommands.SaleShare(WalletCommands.SaleParty.OWNER, " owner-1 ", TEN));

        assertThat(line.party()).isEqualTo(WalletCommands.SaleParty.OWNER);
        assertThat(line.partyType()).isEqualTo(WalletCommands.SharePartyType.USER);
        assertThat(line.userId()).isEqualTo("owner-1");
        assertThat(line.amount()).isEqualTo(Money.of("10"));
    }

    @Test
    void aV1ShareKeepsItsLegacyTypeForEveryRole() {
        assertThat(SaleShares.legacyType(WalletCommands.SaleParty.AGENT)).isEqualTo(WalletCommands.SharePartyType.USER);
        assertThat(SaleShares.legacyType(WalletCommands.SaleParty.REFERRER)).isEqualTo(WalletCommands.SharePartyType.USER);
        assertThat(SaleShares.legacyType(WalletCommands.SaleParty.MEMBER_CASHBACK)).isEqualTo(WalletCommands.SharePartyType.USER);
        assertThat(SaleShares.legacyType(WalletCommands.SaleParty.PROVIDER)).isEqualTo(WalletCommands.SharePartyType.PROVIDER);
        assertThat(SaleShares.legacyType(WalletCommands.SaleParty.PLATFORM)).isEqualTo(WalletCommands.SharePartyType.PLATFORM);
        assertThat(SaleShares.legacyType(WalletCommands.SaleParty.TAX)).isEqualTo(WalletCommands.SharePartyType.TAX);
        assertThat(SaleShares.legacyType(WalletCommands.SaleParty.CUSTOMER_POOL)).isEqualTo(WalletCommands.SharePartyType.CUSTOMER_POOL);
    }

    @Test
    void aV1ShareWithoutAPersonIsKeptUnassigned() {
        PostingService.SaleLine line = SaleShares.line(new WalletCommands.SaleShare(WalletCommands.SaleParty.AGENT, "  ", TEN));

        assertThat(line.userId()).isNull();
    }

    @Test
    void aV2FranchiseShareIsTheOwnersRoleByDefault() {
        PostingService.SaleLine line = SaleShares.line(
                new WalletCommands.SaleShare(null, WalletCommands.SharePartyType.FRANCHISE, "fr-1", TEN));

        assertThat(line.party()).isEqualTo(WalletCommands.SaleParty.OWNER);
        assertThat(line.partyType()).isEqualTo(WalletCommands.SharePartyType.FRANCHISE);
        assertThat(line.userId()).isEqualTo("fr-1");
    }

    @Test
    void aV2AgentAndSystemSharesDeriveTheirRole() {
        assertThat(SaleShares.line(new WalletCommands.SaleShare(null, WalletCommands.SharePartyType.AGENT, "a-1", TEN)).party())
                .isEqualTo(WalletCommands.SaleParty.AGENT);
        assertThat(SaleShares.line(new WalletCommands.SaleShare(null, WalletCommands.SharePartyType.PROVIDER, "d-1", TEN)).party())
                .isEqualTo(WalletCommands.SaleParty.PROVIDER);
        assertThat(SaleShares.line(new WalletCommands.SaleShare(null, WalletCommands.SharePartyType.PLATFORM, null, TEN)).party())
                .isEqualTo(WalletCommands.SaleParty.PLATFORM);
        assertThat(SaleShares.line(new WalletCommands.SaleShare(null, WalletCommands.SharePartyType.TAX, null, TEN)).party())
                .isEqualTo(WalletCommands.SaleParty.TAX);
        assertThat(SaleShares.line(new WalletCommands.SaleShare(null, WalletCommands.SharePartyType.CUSTOMER_POOL, null, TEN)).party())
                .isEqualTo(WalletCommands.SaleParty.CUSTOMER_POOL);
    }

    @Test
    void aV2UserShareKeepsTheRoleItNames() {
        PostingService.SaleLine line = SaleShares.line(
                new WalletCommands.SaleShare(WalletCommands.SaleParty.REFERRER, WalletCommands.SharePartyType.USER, "u-1", TEN));

        assertThat(line.party()).isEqualTo(WalletCommands.SaleParty.REFERRER);
        assertThat(line.partyType()).isEqualTo(WalletCommands.SharePartyType.USER);
    }

    @Test
    void contradictoryOrIncompleteSharesAreRefused() {
        assertInvalid(new WalletCommands.SaleShare(null, WalletCommands.SharePartyType.USER, "u-1", TEN), "role");
        assertInvalid(new WalletCommands.SaleShare(null, WalletCommands.SharePartyType.PLATFORM, "someone", TEN), "names no partyId");
        assertInvalid(new WalletCommands.SaleShare(WalletCommands.SaleParty.PLATFORM, WalletCommands.SharePartyType.FRANCHISE, "fr", TEN),
                "does not go with");
        assertInvalid(new WalletCommands.SaleShare(WalletCommands.SaleParty.OWNER, WalletCommands.SharePartyType.PROVIDER, "d", TEN),
                "does not go with");
        assertInvalid(new WalletCommands.SaleShare(null, null, "x", TEN), "party");
        assertInvalid(null, "party");
        assertThatThrownBy(() -> SaleShares.line(new WalletCommands.SaleShare(WalletCommands.SaleParty.OWNER, "o", BigDecimal.ZERO)))
                .isInstanceOf(WalletDomainException.class);
    }

    private static void assertInvalid(WalletCommands.SaleShare share, String message) {
        assertThatThrownBy(() -> SaleShares.line(share)).isInstanceOf(WalletDomainException.class)
                .hasMessageContaining(message)
                .extracting(e -> ((WalletDomainException) e).errorCode()).isEqualTo(WalletErrorCode.VALIDATION_ERROR);
    }
}
