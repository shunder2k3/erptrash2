package handler

import (
	"net/http"
	"strings"

	"erp/services/api-gateway/internal/grpcclient"
)

type SCMHandler struct {
	client *grpcclient.SCMClient
}

func NewSCMHandler(client *grpcclient.SCMClient) *SCMHandler {
	return &SCMHandler{client: client}
}

// --- Vendor ---

// POST /api/v1/scm/vendors
func (h *SCMHandler) CreateVendor(w http.ResponseWriter, r *http.Request) {
	var req map[string]interface{}
	if err := readJSON(r, &req); err != nil {
		writeError(w, http.StatusBadRequest, "invalid request")
		return
	}
	result, err := h.client.CreateVendor(r.Context(), req)
	if err != nil {
		writeError(w, http.StatusInternalServerError, err.Error())
		return
	}
	writeJSON(w, http.StatusCreated, result)
}

// GET /api/v1/scm/vendors/{id}
func (h *SCMHandler) GetVendor(w http.ResponseWriter, r *http.Request) {
	id := extractID(r.URL.Path, "vendors")
	result, err := h.client.GetVendor(r.Context(), map[string]interface{}{"id": id})
	if err != nil {
		writeError(w, http.StatusNotFound, err.Error())
		return
	}
	writeJSON(w, http.StatusOK, result)
}

// GET /api/v1/scm/vendors?org_id=...
func (h *SCMHandler) ListVendors(w http.ResponseWriter, r *http.Request) {
	req := map[string]interface{}{
		"org_id": r.URL.Query().Get("org_id"),
		"page":   r.URL.Query().Get("page"),
		"size":   r.URL.Query().Get("size"),
	}
	result, err := h.client.ListVendors(r.Context(), req)
	if err != nil {
		writeError(w, http.StatusInternalServerError, err.Error())
		return
	}
	writeJSON(w, http.StatusOK, result)
}

// --- PR ---

// POST /api/v1/scm/prs
func (h *SCMHandler) CreatePR(w http.ResponseWriter, r *http.Request) {
	var req map[string]interface{}
	if err := readJSON(r, &req); err != nil {
		writeError(w, http.StatusBadRequest, "invalid request")
		return
	}
	result, err := h.client.CreatePR(r.Context(), req)
	if err != nil {
		writeError(w, http.StatusInternalServerError, err.Error())
		return
	}
	writeJSON(w, http.StatusCreated, result)
}

// GET /api/v1/scm/prs/{id}
func (h *SCMHandler) GetPR(w http.ResponseWriter, r *http.Request) {
	id := extractID(r.URL.Path, "prs")
	result, err := h.client.GetPR(r.Context(), map[string]interface{}{"id": id})
	if err != nil {
		writeError(w, http.StatusNotFound, err.Error())
		return
	}
	writeJSON(w, http.StatusOK, result)
}

// GET /api/v1/scm/prs?org_id=...&status=...
func (h *SCMHandler) ListPRs(w http.ResponseWriter, r *http.Request) {
	req := map[string]interface{}{
		"org_id": r.URL.Query().Get("org_id"),
		"status": r.URL.Query().Get("status"),
		"page":   r.URL.Query().Get("page"),
		"size":   r.URL.Query().Get("size"),
	}
	result, err := h.client.ListPRs(r.Context(), req)
	if err != nil {
		writeError(w, http.StatusInternalServerError, err.Error())
		return
	}
	writeJSON(w, http.StatusOK, result)
}

// POST /api/v1/scm/prs/{id}/approve
func (h *SCMHandler) ApprovePR(w http.ResponseWriter, r *http.Request) {
	id := extractIDBeforeAction(r.URL.Path, "prs", "approve")
	var req map[string]interface{}
	readJSON(r, &req)
	if req == nil {
		req = make(map[string]interface{})
	}
	req["id"] = id
	result, err := h.client.ApprovePR(r.Context(), req)
	if err != nil {
		writeError(w, http.StatusInternalServerError, err.Error())
		return
	}
	writeJSON(w, http.StatusOK, result)
}

// --- PO ---

// POST /api/v1/scm/pos
func (h *SCMHandler) CreatePO(w http.ResponseWriter, r *http.Request) {
	var req map[string]interface{}
	if err := readJSON(r, &req); err != nil {
		writeError(w, http.StatusBadRequest, "invalid request")
		return
	}
	result, err := h.client.CreatePO(r.Context(), req)
	if err != nil {
		writeError(w, http.StatusInternalServerError, err.Error())
		return
	}
	writeJSON(w, http.StatusCreated, result)
}

// GET /api/v1/scm/pos/{id}
func (h *SCMHandler) GetPO(w http.ResponseWriter, r *http.Request) {
	id := extractID(r.URL.Path, "pos")
	result, err := h.client.GetPO(r.Context(), map[string]interface{}{"id": id})
	if err != nil {
		writeError(w, http.StatusNotFound, err.Error())
		return
	}
	writeJSON(w, http.StatusOK, result)
}

// GET /api/v1/scm/pos?org_id=...&status=...
func (h *SCMHandler) ListPOs(w http.ResponseWriter, r *http.Request) {
	req := map[string]interface{}{
		"org_id": r.URL.Query().Get("org_id"),
		"status": r.URL.Query().Get("status"),
		"page":   r.URL.Query().Get("page"),
		"size":   r.URL.Query().Get("size"),
	}
	result, err := h.client.ListPOs(r.Context(), req)
	if err != nil {
		writeError(w, http.StatusInternalServerError, err.Error())
		return
	}
	writeJSON(w, http.StatusOK, result)
}

// POST /api/v1/scm/pos/{id}/approve
func (h *SCMHandler) ApprovePO(w http.ResponseWriter, r *http.Request) {
	id := extractIDBeforeAction(r.URL.Path, "pos", "approve")
	var req map[string]interface{}
	readJSON(r, &req)
	if req == nil {
		req = make(map[string]interface{})
	}
	req["id"] = id
	result, err := h.client.ApprovePO(r.Context(), req)
	if err != nil {
		writeError(w, http.StatusInternalServerError, err.Error())
		return
	}
	writeJSON(w, http.StatusOK, result)
}

// --- GRN ---

// POST /api/v1/scm/grns
func (h *SCMHandler) CreateGRN(w http.ResponseWriter, r *http.Request) {
	var req map[string]interface{}
	if err := readJSON(r, &req); err != nil {
		writeError(w, http.StatusBadRequest, "invalid request")
		return
	}
	result, err := h.client.CreateGRN(r.Context(), req)
	if err != nil {
		writeError(w, http.StatusInternalServerError, err.Error())
		return
	}
	writeJSON(w, http.StatusCreated, result)
}

// GET /api/v1/scm/grns/{id}
func (h *SCMHandler) GetGRN(w http.ResponseWriter, r *http.Request) {
	id := extractID(r.URL.Path, "grns")
	result, err := h.client.GetGRN(r.Context(), map[string]interface{}{"id": id})
	if err != nil {
		writeError(w, http.StatusNotFound, err.Error())
		return
	}
	writeJSON(w, http.StatusOK, result)
}

// POST /api/v1/scm/grns/{id}/post
func (h *SCMHandler) PostGRN(w http.ResponseWriter, r *http.Request) {
	id := extractIDBeforeAction(r.URL.Path, "grns", "post")
	result, err := h.client.PostGRN(r.Context(), map[string]interface{}{"id": id})
	if err != nil {
		writeError(w, http.StatusInternalServerError, err.Error())
		return
	}
	writeJSON(w, http.StatusOK, result)
}

// --- Vendor Invoice ---

// POST /api/v1/scm/invoices
func (h *SCMHandler) CreateVendorInvoice(w http.ResponseWriter, r *http.Request) {
	var req map[string]interface{}
	if err := readJSON(r, &req); err != nil {
		writeError(w, http.StatusBadRequest, "invalid request")
		return
	}
	result, err := h.client.CreateVendorInvoice(r.Context(), req)
	if err != nil {
		writeError(w, http.StatusInternalServerError, err.Error())
		return
	}
	writeJSON(w, http.StatusCreated, result)
}

// GET /api/v1/scm/invoices/{id}
func (h *SCMHandler) GetVendorInvoice(w http.ResponseWriter, r *http.Request) {
	id := extractID(r.URL.Path, "invoices")
	result, err := h.client.GetVendorInvoice(r.Context(), map[string]interface{}{"id": id})
	if err != nil {
		writeError(w, http.StatusNotFound, err.Error())
		return
	}
	writeJSON(w, http.StatusOK, result)
}

// POST /api/v1/scm/invoices/{id}/match
func (h *SCMHandler) MatchInvoice(w http.ResponseWriter, r *http.Request) {
	id := extractIDBeforeAction(r.URL.Path, "invoices", "match")
	result, err := h.client.MatchInvoice(r.Context(), map[string]interface{}{"id": id})
	if err != nil {
		writeError(w, http.StatusInternalServerError, err.Error())
		return
	}
	writeJSON(w, http.StatusOK, result)
}

// --- Path helpers ---

func extractID(path, resource string) string {
	parts := strings.Split(path, "/")
	for i, p := range parts {
		if p == resource && i+1 < len(parts) {
			return parts[i+1]
		}
	}
	return ""
}

func extractIDBeforeAction(path, resource, action string) string {
	parts := strings.Split(path, "/")
	for i, p := range parts {
		if p == resource && i+1 < len(parts) && i+2 < len(parts) && parts[i+2] == action {
			return parts[i+1]
		}
	}
	return ""
}
