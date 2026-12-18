// Unlit vertex-colour shader for the sky dome and far skyline. No fog, drawn behind everything.
Shader "GlassBreaker/Sky" {
    Properties { _Color ("Tint", Color) = (1,1,1,1) }
    SubShader {
        Tags { "Queue"="Background+10" "RenderType"="Background" "PreviewType"="Skybox" }
        Cull Off ZWrite Off
        Pass {
            CGPROGRAM
            #pragma vertex vert
            #pragma fragment frag
            #include "UnityCG.cginc"
            fixed4 _Color;
            struct v2f { float4 pos : SV_POSITION; fixed4 col : COLOR; };
            v2f vert (appdata_full v) { v2f o; o.pos = UnityObjectToClipPos(v.vertex); o.col = v.color * _Color; return o; }
            fixed4 frag (v2f i) : SV_Target { return i.col; }
            ENDCG
        }
    }
}
