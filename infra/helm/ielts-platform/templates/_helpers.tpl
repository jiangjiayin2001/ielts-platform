{{- define "ielts-platform.name" -}}
{{- default .Chart.Name .Values.nameOverride | trunc 63 | trimSuffix "-" -}}
{{- end -}}

{{- define "ielts-platform.fullname" -}}
{{- if .Values.fullnameOverride -}}
{{- .Values.fullnameOverride | trunc 63 | trimSuffix "-" -}}
{{- else -}}
{{- printf "%s-%s" .Release.Name (include "ielts-platform.name" .) | trunc 63 | trimSuffix "-" -}}
{{- end -}}
{{- end -}}

{{- define "ielts-platform.labels" -}}
helm.sh/chart: {{ printf "%s-%s" .Chart.Name .Chart.Version | replace "+" "_" | quote }}
app.kubernetes.io/part-of: ielts-platform
app.kubernetes.io/managed-by: {{ .Release.Service | quote }}
app.kubernetes.io/instance: {{ .Release.Name | quote }}
app.kubernetes.io/version: {{ .Chart.AppVersion | quote }}
{{- end -}}

{{- define "ielts-platform.serviceLabels" -}}
{{ include "ielts-platform.labels" .root }}
app.kubernetes.io/name: {{ .service | quote }}
{{- end -}}
{{/*
Trusted proxy CIDRs for business-api. Local environments fall back to the Kind default
(10.244.0.0/16); staging/production and any custom environment must set
businessApi.trustedProxies explicitly, otherwise rendering fails instead of shipping a
silently wrong CIDR.
*/}}
{{- define "ielts-platform.trustedProxies" -}}
{{- $env := .Values.config.appEnv | default "development" | lower -}}
{{- $trusted := .Values.businessApi.trustedProxies | default "" | trim -}}
{{- if $trusted -}}
{{- $trusted -}}
{{- else if has $env (list "development" "dev" "local" "test") -}}
10.244.0.0/16
{{- else -}}
{{- fail (printf "businessApi.trustedProxies must be set explicitly when config.appEnv=%q: non-local environments have no default. Pass the cluster Pod CIDR, e.g. --set businessApi.trustedProxies=<pod-cidr> (Kind default: 10.244.0.0/16)." $env) -}}
{{- end -}}
{{- end -}}
