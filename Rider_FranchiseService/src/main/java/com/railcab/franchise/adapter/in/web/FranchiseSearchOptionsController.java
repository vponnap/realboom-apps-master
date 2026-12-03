package com.railcab.franchise.adapter.in.web;

import com.railcab.franchise.common.CommonResponseObject;
import com.railcab.franchise.domain.FranchiseSettings;
import com.railcab.franchise.domain.wallet.AgentWalletPolicy;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import java.util.Map;

/** Configuration needed by plan forms and lists, independent of indexed plan records. */
@RestController
@RequestMapping(WebConstants.BASE+"/plans/options")
public class FranchiseSearchOptionsController {
 private final FranchiseSettings settings;
 private final AgentWalletPolicy wallet;
 public FranchiseSearchOptionsController(FranchiseSettings settings,AgentWalletPolicy wallet){this.settings=settings;this.wallet=wallet;}
 @GetMapping
 public CommonResponseObject options(){return CommonResponseObject.success(Map.of("defaultCurrency",settings.currency(),
  "countries",settings.countries(),"agentWalletMultiplier",wallet.multiplier()));}
}
