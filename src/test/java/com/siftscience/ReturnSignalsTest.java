package com.siftscience;

import static java.net.HttpURLConnection.HTTP_OK;

import com.siftscience.model.CreateOrderFieldSet;
import com.siftscience.model.EventResponseBody;
import com.siftscience.model.ScoreResponse;
import okhttp3.OkHttpClient;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import org.junit.Assert;
import org.junit.Test;

import java.util.Map;

public class ReturnSignalsTest {
    private static final String BASE = "/v205/events";

    private static SiftClient client(MockWebServer server) {
        return new SiftClient("YOUR_API_KEY", "YOUR_ACCOUNT_ID",
            new OkHttpClient.Builder()
                .addInterceptor(OkHttpUtils.urlRewritingInterceptor(server))
                .build());
    }

    private static EventRequest build(MockWebServer server) {
        return client(server).buildRequest(new CreateOrderFieldSet().setUserId("billy_jones_301"));
    }

    private static String pathOf(EventRequest request, MockWebServer server) throws Exception {
        server.enqueue(new MockResponse().setResponseCode(HTTP_OK).setBody("{\"status\":0}"));
        request.send();
        return server.takeRequest().getPath();
    }

    private static EventResponse send(String body) throws Exception {
        MockWebServer server = new MockWebServer();
        server.enqueue(new MockResponse().setResponseCode(HTTP_OK).setBody(body));
        server.start();
        try {
            return build(server).withScores("payment_abuse").withSignals("country").send();
        } finally {
            server.shutdown();
        }
    }

    private String path(java.util.function.Function<EventRequest, EventRequest> f) throws Exception {
        MockWebServer server = new MockWebServer();
        server.start();
        try {
            return pathOf(f.apply(build(server)), server);
        } finally {
            server.shutdown();
        }
    }

    @Test
    public void testAbsentWhenNotSetOrEmptyOrAllBlank() throws Exception {
        Assert.assertEquals(BASE, path(r -> r));
        Assert.assertEquals(BASE, path(r -> r.withSignals()));
        Assert.assertEquals(BASE, path(r -> r.withSignals((String[]) null)));
        Assert.assertEquals(BASE, path(r -> r.withSignals(null, "", "  ")));
    }

    @Test
    public void testSingleAndMultipleAliases() throws Exception {
        Assert.assertEquals(BASE + "?return_signals=country", path(r -> r.withSignals("country")));
        Assert.assertEquals(BASE + "?return_signals=country,ip_network,account_age_days",
            path(r -> r.withSignals("country", "ip_network", "account_age_days")));
    }

    @Test
    public void testCleaningKeepsOrderAndFirstOccurrence() throws Exception {
        Assert.assertEquals(BASE + "?return_signals=ip_network,country,account_age_days",
            path(r -> r.withSignals(" ip_network ", null, "country", "", "ip_network",
                "account_age_days", "country ")));
    }

    @Test
    public void testSixteenAliasesSentUnchanged() throws Exception {
        String[] aliases = new String[16];
        StringBuilder expected = new StringBuilder(BASE + "?return_signals=");
        for (int i = 0; i < 16; i++) {
            aliases[i] = "alias_" + i;
            expected.append(i == 0 ? "" : ",").append(aliases[i]);
        }
        Assert.assertEquals(expected.toString(), path(r -> r.withSignals(aliases)));
    }

    @Test
    public void testDoesNotEnableReturnScore() throws Exception {
        Assert.assertEquals(BASE + "?return_signals=country", path(r -> r.withSignals("country")));
    }

    @Test
    public void testComposesWithOtherOptions() throws Exception {
        Assert.assertEquals(BASE + "?return_workflow_status=true&return_route_info=true"
                + "&fields=score_percentiles,warnings"
                + "&abuse_types=payment_abuse&return_signals=country,ip_network",
            path(r -> r.withScores("payment_abuse").withWorkflowStatus().withRouteInfo()
                .withScorePercentiles().withWarnings().withSignals("country", "ip_network")));
        Assert.assertEquals(BASE + "?return_score=true&abuse_types=payment_abuse"
                + "&return_signals=country",
            path(r -> r.withSignals("country").withScores("payment_abuse")));
    }

    @Test
    public void testResponseWithSignalsAndErrors() throws Exception {
        EventResponse response = send("{\"status\":0,\"score_response\":{\"status\":0,"
            + "\"signals\":{\"country\":\"US\",\"ip_network\":null,\"account_age_days\":\"412.0\"},"
            + "\"signal_errors\":{\"not_a_real_signal\":\"INVALID_SIGNAL\","
            + "\"is_browser_login\":\"NOT_SUPPORTED_FOR_PRODUCT\",\"x\":\"SOMETHING_NEW\"}}}");
        Map<String, String> signals = response.getSignals();
        Assert.assertEquals(3, signals.size());
        Assert.assertEquals("US", signals.get("country"));
        // A null value must survive Gson deserialization as a present key.
        Assert.assertTrue(signals.containsKey("ip_network"));
        Assert.assertNull(signals.get("ip_network"));
        Assert.assertEquals("412.0", signals.get("account_age_days"));
        Map<String, String> errors = response.getSignalErrors();
        Assert.assertEquals("INVALID_SIGNAL", errors.get("not_a_real_signal"));
        Assert.assertEquals("NOT_SUPPORTED_FOR_PRODUCT", errors.get("is_browser_login"));
        Assert.assertEquals("SOMETHING_NEW", errors.get("x"));
    }

    @Test
    public void testResponseWithoutSignals() throws Exception {
        EventResponse response = send("{\"status\":0,\"score_response\":{\"status\":0}}");
        Assert.assertNull(response.getSignals());
        Assert.assertNull(response.getSignalErrors());
        EventResponse noScoreResponse = send("{\"status\":0}");
        Assert.assertNull(noScoreResponse.getSignals());
        Assert.assertNull(noScoreResponse.getSignalErrors());
    }

    @Test
    public void testResponseWithOnlySignalErrors() throws Exception {
        ScoreResponse scoreResponse = EventResponseBody.fromJson("{\"status\":0,"
            + "\"score_response\":{\"status\":0,"
            + "\"signal_errors\":{\"nope\":\"INVALID_SIGNAL\"}}}").getScoreResponse();
        Assert.assertNull(scoreResponse.getSignals());
        Assert.assertEquals("INVALID_SIGNAL", scoreResponse.getSignalErrors().get("nope"));
    }
}
