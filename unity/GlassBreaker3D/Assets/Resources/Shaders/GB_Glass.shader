// Breakable glass pane: tinted, see-through, with a bright frame, a diagonal sheen and crack lines
// that grow with _Damage (0 = intact, 1 = about to shatter).
Shader "GlassBreaker/Glass" {
    Properties {
        _Color ("Tint", Color) = (0.45,0.9,1,0.32)
        _Edge ("Frame colour", Color) = (0.8,1,1,1)
        _Damage ("Damage", Range(0,1)) = 0
    }
    SubShader {
        Tags { "Queue"="Transparent" "RenderType"="Transparent" "IgnoreProjector"="True" }
        Blend SrcAlpha OneMinusSrcAlpha
        Cull Off ZWrite Off
        Pass {
            CGPROGRAM
            #pragma vertex vert
            #pragma fragment frag
            #pragma multi_compile_fog
            #include "UnityCG.cginc"
            fixed4 _Color; fixed4 _Edge; half _Damage;
            struct appdata { float4 vertex : POSITION; float2 uv : TEXCOORD0; fixed4 color : COLOR; };
            struct v2f { float4 pos : SV_POSITION; float2 uv : TEXCOORD0; fixed4 col : COLOR; UNITY_FOG_COORDS(1) };
            v2f vert (appdata v) {
                v2f o; o.pos = UnityObjectToClipPos(v.vertex); o.uv = v.uv; o.col = v.color;
                UNITY_TRANSFER_FOG(o, o.pos); return o;
            }
            fixed4 frag (v2f i) : SV_Target {
                float2 uv = i.uv;
                float2 e = min(uv, 1 - uv);
                float frame = 1 - smoothstep(0.0, 0.045, min(e.x, e.y * 0.6));
                float sheen = smoothstep(0.08, 0.0, abs(frac(uv.x * 0.9 + uv.y * 0.55) - 0.35)) * 0.55
                            + smoothstep(0.03, 0.0, abs(frac(uv.x * 0.9 + uv.y * 0.55) - 0.47)) * 0.35;
                // radial cracks around an impact point
                float2 p = uv - float2(0.52, 0.42);
                float ang = atan2(p.y, p.x);
                float rays = pow(abs(sin(ang * 7.0 + 1.3)), 40.0) + pow(abs(sin(ang * 4.0 + 0.4)), 60.0);
                float ring = smoothstep(0.012, 0.0, abs(length(p) - 0.12)) + smoothstep(0.012, 0.0, abs(length(p) - 0.26));
                float cracks = saturate(rays + ring * 0.8) * step(length(p), _Damage * 0.75) * step(0.001, _Damage);
                fixed4 c = _Color * i.col;
                c.rgb += sheen * 0.8 + cracks;
                c.a = saturate(c.a + sheen * 0.25 + cracks * 0.8);
                c = lerp(c, _Edge, frame);
                UNITY_APPLY_FOG(i.fogCoord, c);
                return c;
            }
            ENDCG
        }
    }
}
