// Additive glow drawn with the sky (sun halo, nebulae, planet rings). No fog; scenery draws over it.
Shader "GlassBreaker/SkyGlow" {
    Properties { _Color ("Tint", Color) = (1,1,1,1) }
    SubShader {
        Tags { "Queue"="Background+20" "RenderType"="Background" }
        Blend SrcAlpha One
        Cull Off ZWrite Off
        Pass {
            CGPROGRAM
            #pragma vertex vert
            #pragma fragment frag
            #include "UnityCG.cginc"
            fixed4 _Color;
            struct appdata { float4 vertex : POSITION; float2 uv : TEXCOORD0; fixed4 color : COLOR; };
            struct v2f { float4 pos : SV_POSITION; float2 uv : TEXCOORD0; fixed4 col : COLOR; };
            v2f vert (appdata v) { v2f o; o.pos = UnityObjectToClipPos(v.vertex); o.uv = v.uv; o.col = v.color * _Color; return o; }
            fixed4 frag (v2f i) : SV_Target {
                float2 d = i.uv * 2 - 1;
                float f = saturate(1 - dot(d, d));
                fixed4 c = i.col; c.a *= f * f;
                return c;
            }
            ENDCG
        }
    }
}
