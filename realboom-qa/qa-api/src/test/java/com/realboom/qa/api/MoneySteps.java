package com.realboom.qa.api;

import com.realboom.qa.core.Api;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import io.restassured.specification.RequestSpecification;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Steps for the wallet and payment areas. They only ever send requests that must be refused (no token, no body fields,
 * a forged webhook), so no money moves on any environment these scenarios run against.
 */
public class MoneySteps {
    /** What a payment provider's webhook looks like, but signed by nobody we trust. */
    private static final String FORGED_WEBHOOK_BODY = "{\"event\":\"payment.captured\",\"payload\":{\"payment\":{\"entity\":"
            + "{\"id\":\"pay_qa_forged\",\"amount\":100000,\"status\":\"captured\"}}}}";
    private static final String FORGED_SIGNATURE = "0000000000000000000000000000000000000000000000000000000000000000";
    private static final String SIGNATURE_HEADER = "X-Razorpay-Signature";

    private final World world;

    public MoneySteps(World world) {
        this.world = world;
    }

    @When("I send POST {string} on the {word} service with no body fields without a token")
    public void postEmptyWithoutToken(String path, String service) {
        world.response = Api.to(service).body("{}").post(path);
    }

    @When("I send POST {string} on the {word} service with no body fields as the QA admin")
    public void postEmptyAsAdmin(String path, String service) {
        RequestSpecification spec = Api.to(service).header("Authorization", "Bearer " + world.accessToken).body("{}");
        world.response = spec.post(path);
    }

    @When("I send POST {string} on the {word} service with no body fields with my token")
    public void postEmptyWithMyToken(String path, String service) {
        world.response = Api.to(service).header("Authorization", "Bearer " + world.accessToken).body("{}").post(path);
    }

    @When("I send a forged webhook to {string} on the {word} service")
    public void forgedWebhook(String path, String service) {
        world.response = Api.to(service)
                .header(SIGNATURE_HEADER, FORGED_SIGNATURE)
                .header("X-Razorpay-Event-Id", "evt_qa_forged_" + System.nanoTime())
                .body(FORGED_WEBHOOK_BODY)
                .post(path);
    }

    @When("I send a webhook with no signature to {string} on the {word} service")
    public void unsignedWebhook(String path, String service) {
        world.response = Api.to(service).body(FORGED_WEBHOOK_BODY).post(path);
    }

    @Then("the webhook is not accepted")
    public void webhookNotAccepted() {
        assertThat(world.response.statusCode())
                .as("HTTP status of a webhook that is not signed by the payment provider (must be a refusal, never 2xx)")
                .isBetween(400, 499);
    }
}
