package handler

import (
	"context"
	"net/http"
	"strings"
)

// grpcInvoker is the signature for gRPC client invoke methods.
type grpcInvoker func(ctx context.Context, req map[string]interface{}) (map[string]interface{}, error)

// postAndReply reads JSON body, invokes gRPC, and writes the result.
func postAndReply(w http.ResponseWriter, r *http.Request, invoke grpcInvoker, statusCode int) {
	var req map[string]interface{}
	if err := readJSON(r, &req); err != nil {
		writeError(w, http.StatusBadRequest, "invalid request")
		return
	}
	result, err := invoke(r.Context(), req)
	if err != nil {
		writeError(w, http.StatusInternalServerError, err.Error())
		return
	}
	writeJSON(w, statusCode, result)
}

// getByPathID extracts ID from URL path segment and invokes gRPC.
func getByPathID(w http.ResponseWriter, r *http.Request, segment string, invoke grpcInvoker) {
	id := extractPathID(r.URL.Path, segment)
	if id == "" {
		writeError(w, http.StatusBadRequest, "missing id")
		return
	}
	result, err := invoke(r.Context(), map[string]interface{}{"id": id})
	if err != nil {
		writeError(w, http.StatusNotFound, err.Error())
		return
	}
	writeJSON(w, http.StatusOK, result)
}

// postWithPathID extracts ID from URL and merges it into the JSON body for gRPC.
func postWithPathID(w http.ResponseWriter, r *http.Request, segment string, invoke grpcInvoker) {
	id := extractPathID(r.URL.Path, segment)
	var req map[string]interface{}
	readJSON(r, &req)
	if req == nil {
		req = make(map[string]interface{})
	}
	req["id"] = id
	result, err := invoke(r.Context(), req)
	if err != nil {
		writeError(w, http.StatusInternalServerError, err.Error())
		return
	}
	writeJSON(w, http.StatusOK, result)
}

// queryForward builds a map from query params and invokes gRPC.
func queryForward(w http.ResponseWriter, r *http.Request, invoke grpcInvoker, keys ...string) {
	req := make(map[string]interface{})
	for _, k := range keys {
		if v := r.URL.Query().Get(k); v != "" {
			req[k] = v
		}
	}
	result, err := invoke(r.Context(), req)
	if err != nil {
		writeError(w, http.StatusInternalServerError, err.Error())
		return
	}
	writeJSON(w, http.StatusOK, result)
}

// extractPathID finds the segment after the given key in the URL path.
func extractPathID(path, segment string) string {
	parts := strings.Split(path, "/")
	for i, p := range parts {
		if p == segment && i+1 < len(parts) {
			return parts[i+1]
		}
	}
	return ""
}
