package com.siftscience;

import com.siftscience.exception.InvalidFieldException;
import com.siftscience.exception.MissingFieldException;
import com.siftscience.model.GlobalProfileLookupFieldSet;
import okhttp3.OkHttpClient;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import org.junit.Assert;
import org.junit.Test;
import org.skyscreamer.jsonassert.JSONAssert;

import static java.net.HttpURLConnection.HTTP_BAD_REQUEST;
import static java.net.HttpURLConnection.HTTP_OK;

public class GlobalProfileLookupTest {
    private static final String FOUND_BODY = "{\n" +
            "  \"status\": 0,\n" +
            "  \"error_message\": \"OK\",\n" +
            "  \"error_code\": null,\n" +
            "  \"lookback_months\": 12,\n" +
            "  \"profile_summary\": {\n" +
            "    \"identity_found\": true,\n" +
            "    \"has_links\": true,\n" +
            "    \"link_count\": 7,\n" +
            "    \"linked_accounts_count_per_industry\": {\"finances\": 3, \"internet\": 4}\n" +
            "  },\n" +
            "  \"identity_age\": {\"oldest_account_age_timestamp\": 1681090536},\n" +
            "  \"locations\": {\"unique_billing_addresses\": 2, \"location_connected_accounts\": "
            + "[{\"city\": \"Kyiv\", \"region\": \"30\", \"country\": \"UA\"}]}\n" +
            "}";

    private static final String NOT_FOUND_BODY = "{\n" +
            "  \"status\": 0,\n" +
            "  \"error_message\": \"OK\",\n" +
            "  \"error_code\": null,\n" +
            "  \"lookback_months\": null,\n" +
            "  \"profile_summary\": {\n" +
            "    \"identity_found\": false,\n" +
            "    \"has_links\": null,\n" +
            "    \"link_count\": null,\n" +
            "    \"linked_accounts_count_per_industry\": null\n" +
            "  },\n" +
            "  \"identity_age\": null,\n" +
            "  \"user_decisions\": null,\n" +
            "  \"chargebacks\": null,\n" +
            "  \"orders\": null,\n" +
            "  \"transactions\": null,\n" +
            "  \"locations\": null\n" +
            "}";

    private MockWebServer server;

    private SiftClient start(int code, String body) throws Exception {
        server = new MockWebServer();
        server.enqueue(new MockResponse().setResponseCode(code).setBody(body));
        server.start();
        return new SiftClient("YOUR_API_KEY", "YOUR_ACCOUNT_ID",
                new OkHttpClient.Builder()
                        .addInterceptor(OkHttpUtils.urlRewritingInterceptor(server))
                        .build());
    }

    private RecordedRequest lookup(GlobalProfileLookupFieldSet fields) throws Exception {
        SiftClient client = start(HTTP_OK, NOT_FOUND_BODY);
        client.buildRequest(fields).send();
        return server.takeRequest();
    }

    private void assertRejected(GlobalProfileLookupFieldSet fields,
                                Class<? extends Exception> expected) throws Exception {
        SiftClient client = start(HTTP_OK, NOT_FOUND_BODY);
        try {
            client.buildRequest(fields).send();
            Assert.fail("Expected " + expected.getSimpleName());
        } catch (Exception e) {
            Assert.assertEquals(expected, e.getClass());
        }
        Assert.assertEquals(0, server.getRequestCount());
    }

    @Test
    public void testLookupByEmailParsesFullResponse() throws Exception {
        SiftClient client = start(HTTP_OK, FOUND_BODY);
        GlobalProfileLookupResponse siftResponse = client.buildRequest(
                new GlobalProfileLookupFieldSet().setEmail("jane.doe@example.com")).send();

        RecordedRequest request = server.takeRequest();
        Assert.assertEquals("POST", request.getMethod());
        Assert.assertEquals("/v3/accounts/YOUR_ACCOUNT_ID/global_profile/lookup",
                request.getPath());
        Assert.assertEquals("Basic WU9VUl9BUElfS0VZOg==", request.getHeader("Authorization"));
        Assert.assertTrue(request.getHeader("Content-Type").startsWith("application/json"));
        JSONAssert.assertEquals("{\"email\": \"jane.doe@example.com\"}",
                request.getBody().readUtf8(), true);

        Assert.assertEquals(HTTP_OK, siftResponse.getHttpStatusCode());
        Assert.assertTrue(siftResponse.getBody().getProfileSummary().getIdentityFound());
        Assert.assertEquals(Long.valueOf(7),
                siftResponse.getBody().getProfileSummary().getLinkCount());
        Assert.assertEquals("30", siftResponse.getBody().getLocations()
                .getLocationConnectedAccounts().get(0).getRegion());
    }

    @Test
    public void testLookupIdentityNotFound() throws Exception {
        SiftClient client = start(HTTP_OK, NOT_FOUND_BODY);
        GlobalProfileLookupResponse siftResponse = client.buildRequest(
                new GlobalProfileLookupFieldSet().setEmail("unknown@example.com")).send();

        Assert.assertTrue(siftResponse.isOk());
        Assert.assertFalse(siftResponse.getBody().getProfileSummary().getIdentityFound());
        Assert.assertNull(siftResponse.getBody().getLookbackMonths());
        Assert.assertNull(siftResponse.getBody().getIdentityAge());
        Assert.assertNull(siftResponse.getBody().getUserDecisions());
        Assert.assertNull(siftResponse.getBody().getChargebacks());
        Assert.assertNull(siftResponse.getBody().getOrders());
        Assert.assertNull(siftResponse.getBody().getTransactions());
        Assert.assertNull(siftResponse.getBody().getLocations());
    }

    @Test
    public void testGlobalOnlyQueryParamSentOnlyWhenSet() throws Exception {
        Assert.assertEquals("/v3/accounts/YOUR_ACCOUNT_ID/global_profile/lookup?global_only=true",
                lookup(new GlobalProfileLookupFieldSet().setEmail("a@example.com")
                        .setGlobalOnly(true)).getPath());
        Assert.assertEquals("/v3/accounts/YOUR_ACCOUNT_ID/global_profile/lookup?global_only=false",
                lookup(new GlobalProfileLookupFieldSet().setEmail("a@example.com")
                        .setGlobalOnly(false)).getPath());
        Assert.assertEquals("/v3/accounts/YOUR_ACCOUNT_ID/global_profile/lookup",
                lookup(new GlobalProfileLookupFieldSet().setEmail("a@example.com")).getPath());
    }

    @Test
    public void testAccountIdIsPercentEncoded() throws Exception {
        server = new MockWebServer();
        server.enqueue(new MockResponse().setResponseCode(HTTP_OK).setBody(NOT_FOUND_BODY));
        server.start();
        SiftClient client = new SiftClient("YOUR_API_KEY", "acct/1 2",
                new OkHttpClient.Builder()
                        .addInterceptor(OkHttpUtils.urlRewritingInterceptor(server))
                        .build());
        client.buildRequest(new GlobalProfileLookupFieldSet().setEmail("a@example.com")).send();
        Assert.assertEquals("/v3/accounts/acct%2F1%202/global_profile/lookup",
                server.takeRequest().getPath());
    }

    @Test
    public void testEmailIsTrimmedAndPhoneNormalized() throws Exception {
        RecordedRequest request = lookup(new GlobalProfileLookupFieldSet()
                .setEmail("  jane.doe@example.com \n").setPhone("+1 (480) 691-8794"));
        JSONAssert.assertEquals(
                "{\"email\": \"jane.doe@example.com\", \"phone\": \"+14806918794\"}",
                request.getBody().readUtf8(), true);
    }

    @Test
    public void testValidPhoneFormats() throws Exception {
        for (String[] pair : new String[][] {
                {"+14806918794", "+14806918794"},
                {"+44 20 7183 8750", "+442071838750"},
                {"+61.2.9123.4567", "+61291234567"},
                {"+12345678", "+12345678"},
                {"+123456789012345", "+123456789012345"}}) {
            RecordedRequest request = lookup(new GlobalProfileLookupFieldSet()
                    .setEmail("a@example.com").setPhone(pair[0]));
            JSONAssert.assertEquals("{\"email\": \"a@example.com\", \"phone\": \"" + pair[1]
                    + "\"}", request.getBody().readUtf8(), true);
        }
    }

    @Test
    public void testPhoneOmittedWhenAbsentOrBlank() throws Exception {
        for (String phone : new String[] {null, "", "   "}) {
            RecordedRequest request = lookup(new GlobalProfileLookupFieldSet()
                    .setEmail("a@example.com").setPhone(phone));
            JSONAssert.assertEquals("{\"email\": \"a@example.com\"}",
                    request.getBody().readUtf8(), true);
        }
    }

    @Test
    public void testInvalidPhonesRejected() throws Exception {
        for (String phone : new String[] {"4806918794", "(480) 691-8794", "001 480 691 8794",
                "+1234567", "+1234567890123456", "+0123456789", "+1480abc8794"}) {
            assertRejected(new GlobalProfileLookupFieldSet()
                    .setEmail("a@example.com").setPhone(phone), InvalidFieldException.class);
        }
    }

    @Test
    public void testEmailRequired() throws Exception {
        for (String email : new String[] {null, "", "   \t"}) {
            assertRejected(new GlobalProfileLookupFieldSet().setEmail(email),
                    MissingFieldException.class);
        }
    }

    @Test
    public void testPhoneOnlyRejected() throws Exception {
        assertRejected(new GlobalProfileLookupFieldSet().setPhone("+14806918794"),
                MissingFieldException.class);
    }

    @Test
    public void testEmailLengthLimit() throws Exception {
        String at320 = repeat('a', 320 - "@x.co".length()) + "@x.co";
        lookup(new GlobalProfileLookupFieldSet().setEmail(at320));
        assertRejected(new GlobalProfileLookupFieldSet().setEmail(at320 + "m"),
                InvalidFieldException.class);
    }

    @Test
    public void testErrorResponseIsVisibleToCaller() throws Exception {
        SiftClient client = start(HTTP_BAD_REQUEST, "{\"status\": 55, \"error_message\": "
                + "\"bad\", \"error_code\": \"INVALID_PARAMETER\"}");
        try {
            client.buildRequest(new GlobalProfileLookupFieldSet().setEmail("a@example.com")).send();
            Assert.fail("Expected MissingFieldException");
        } catch (MissingFieldException e) {
            GlobalProfileLookupResponse r = (GlobalProfileLookupResponse) e.getSiftResponse();
            Assert.assertEquals(Integer.valueOf(55), r.getBody().getStatus());
            Assert.assertEquals("INVALID_PARAMETER", r.getBody().getErrorCode());
        }
    }

    private static String repeat(char c, int n) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < n; i++) {
            sb.append(c);
        }
        return sb.toString();
    }
}
