package com.railcab.train.search;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.NullNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.railcab.train.irctc.IrctcClient;
import com.railcab.train.irctc.IrctcResult;
import org.springframework.stereotype.Service;

/**
 * State and city lookup for a GST pin code, via the IRCTC user registration service
 * ({@code IrctcProperties.userRegBaseUrl}, never a hard-coded host).
 */
@Service
public class TrainGstPinService {

    private final IrctcClient irctc;

    public TrainGstPinService(IrctcClient irctc) {
        this.irctc = irctc;
    }

    /**
     * @param pincode 6 digit pin code (validated here as well)
     * @return {@code state}, {@code stateList} and {@code cityList}
     * @throws com.railcab.train.common.TrainException 400 for a malformed pin code; 504, 503 or 502 when IRCTC fails
     */
    public ObjectNode fetch(String pincode) {
        String valid = SearchInputValidator.pinCode(pincode);
        String url = irctc.properties().userRegBaseUrl() + SearchConstants.PATH_PIN + valid;
        IrctcResult result = irctc.getResult(url, null, SearchConstants.GST_PIN_TIMEOUT);
        if (!result.isOk() || result.body() == null) {
            throw IrctcFailureMapper.toException(result, "looking up the PIN code");
        }
        return project(result.body());
    }

    /** Keeps only the three fields the apps use. Package-private for tests. */
    static ObjectNode project(JsonNode data) {
        JsonNodeFactory f = JsonNodeFactory.instance;
        ObjectNode out = f.objectNode();
        out.set("state", data.has("state") ? data.get("state") : NullNode.getInstance());
        out.set("stateList", data.has("stateList") ? data.get("stateList") : f.arrayNode());
        out.set("cityList", data.has("cityList") ? data.get("cityList") : f.arrayNode());
        return out;
    }
}
