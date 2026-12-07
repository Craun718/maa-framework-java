package top.natsuu.maafw.pipeline;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.Map;

/** BindTarget action parameters. */
public final class JBindTarget implements JActionParam {

    public Map<String, String> win32 = Map.of();
    @JsonProperty("bind_timeout")
    public long bindTimeout = 20000;
}
