// Additive glow for light halos, ball trails, sparks and holograms. Fades to black in fog.
Shader "GlassBreaker/Additive" {
    Properties { _Color ("Tint", Color) = (1,1,1,1) }
    SubShader {
        Tags { "Queue"="Transparent+20" "RenderType"="Transparent" "IgnoreProjector"="True" }
        Blend SrcAlpha One
        Cull Off ZWrite Off
        Pass {
            CGPROGRAM
            #pragma vertex vert
            #pragma fragment frag
            #pragma multi_compile_fog
            #pragma multi_compile_instancing
            #include "UnityCG.cginc"
            UNITY_INSTANCING_BUFFER_START(Props)
                UNITY_DEFINE_INSTANCED_PROP(fixed4, _Color)
            UNITY_INSTANCING_BUFFER_END(Props)
            struct appdata { float4 vertex : POSITION; float2 uv : TEXCOORD0; fixed4 color : COLOR; UNITY_VERTEX_INPUT_INSTANCE_ID };
            struct v2f { float4 pos : SV_POSITION; float2 uv : TEXCOORD0; fixed4 col : COLOR; UNITY_FOG_COORDS(1) };
            v2f vert (appdata v) {
                v2f o; UNITY_SETUP_INSTANCE_ID(v);
                o.pos = UnityObjectToClipPos(v.vertex); o.uv = v.uv;
                o.col = v.color * UNITY_ACCESS_INSTANCED_PROP(Props, _Color);
                UNITY_TRANSFER_FOG(o, o.pos); return o;
            }
            fixed4 frag (v2f i) : SV_Target {
                // uv (0..1) -> soft round falloff; meshes without a halo use uv = (0.5, 0.5).
                float2 d = i.uv * 2 - 1;
                float f = saturate(1 - dot(d, d));
                fixed4 c = i.col; c.a *= f * f;
                UNITY_APPLY_FOG_COLOR(i.fogCoord, c, fixed4(0,0,0,0));
                return c;
            }
            ENDCG
        }
    }
}
