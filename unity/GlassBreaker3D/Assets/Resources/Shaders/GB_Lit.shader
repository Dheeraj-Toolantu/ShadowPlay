// Lit vertex-colour shader used by every procedural mesh in the game.
// RGB = albedo. Alpha < 1 makes the colour glow: emission = rgb * (1 - a) * _Glow.
// A soft rim light gives the stylised "hero" edge highlight.
Shader "GlassBreaker/Lit" {
    Properties {
        _Smooth ("Smoothness", Range(0,1)) = 0.35
        _Glow ("Glow strength", Range(0,6)) = 1.5
        _RimColor ("Rim colour", Color) = (0.55,0.75,1,1)
        _RimPower ("Rim power", Range(0.5,8)) = 3
        _RimStrength ("Rim strength", Range(0,2)) = 0.35
    }
    SubShader {
        Tags { "RenderType"="Opaque" }
        LOD 200
        CGPROGRAM
        #pragma surface surf Standard vertex:vert
        #pragma target 3.0
        #pragma multi_compile_instancing
        struct Input { float4 color : COLOR; float rim; };
        half _Smooth; half _Glow; fixed4 _RimColor; half _RimPower; half _RimStrength;
        void vert (inout appdata_full v, out Input o) {
            UNITY_INITIALIZE_OUTPUT(Input, o);
            float3 n = UnityObjectToWorldNormal(v.normal);
            float3 vd = normalize(WorldSpaceViewDir(v.vertex));
            o.rim = 1.0 - saturate(dot(n, vd));
        }
        void surf (Input IN, inout SurfaceOutputStandard o) {
            o.Albedo = IN.color.rgb;
            o.Smoothness = _Smooth;
            o.Metallic = 0;
            half glow = 1.0 - IN.color.a;
            o.Emission = IN.color.rgb * glow * _Glow + _RimColor.rgb * pow(IN.rim, _RimPower) * _RimStrength;
            o.Alpha = 1;
        }
        ENDCG
    }
    FallBack "Diffuse"
}
