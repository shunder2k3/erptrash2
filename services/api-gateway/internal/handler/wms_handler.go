package handler

import (
	"net/http"
	"strings"

	"erp/services/api-gateway/internal/grpcclient"
)

type WMSHandler struct {
	client *grpcclient.WMSClient
}

func NewWMSHandler(client *grpcclient.WMSClient) *WMSHandler {
	return &WMSHandler{client: client}
}

// POST /api/v1/wms/stock-in
func (h *WMSHandler) StockIn(w http.ResponseWriter, r *http.Request) {
	var req map[string]interface{}
	if err := readJSON(r, &req); err != nil {
		writeError(w, http.StatusBadRequest, "invalid request")
		return
	}
	result, err := h.client.StockIn(r.Context(), req)
	if err != nil {
		writeError(w, http.StatusInternalServerError, err.Error())
		return
	}
	writeJSON(w, http.StatusCreated, result)
}

// POST /api/v1/wms/stock-out
func (h *WMSHandler) StockOut(w http.ResponseWriter, r *http.Request) {
	var req map[string]interface{}
	if err := readJSON(r, &req); err != nil {
		writeError(w, http.StatusBadRequest, "invalid request")
		return
	}
	result, err := h.client.StockOut(r.Context(), req)
	if err != nil {
		writeError(w, http.StatusInternalServerError, err.Error())
		return
	}
	writeJSON(w, http.StatusCreated, result)
}

// POST /api/v1/wms/adjust
func (h *WMSHandler) AdjustStock(w http.ResponseWriter, r *http.Request) {
	var req map[string]interface{}
	if err := readJSON(r, &req); err != nil {
		writeError(w, http.StatusBadRequest, "invalid request")
		return
	}
	result, err := h.client.AdjustStock(r.Context(), req)
	if err != nil {
		writeError(w, http.StatusInternalServerError, err.Error())
		return
	}
	writeJSON(w, http.StatusCreated, result)
}

// POST /api/v1/wms/reserve
func (h *WMSHandler) ReserveStock(w http.ResponseWriter, r *http.Request) {
	var req map[string]interface{}
	if err := readJSON(r, &req); err != nil {
		writeError(w, http.StatusBadRequest, "invalid request")
		return
	}
	result, err := h.client.ReserveStock(r.Context(), req)
	if err != nil {
		writeError(w, http.StatusInternalServerError, err.Error())
		return
	}
	writeJSON(w, http.StatusOK, result)
}

// POST /api/v1/wms/release
func (h *WMSHandler) ReleaseReserve(w http.ResponseWriter, r *http.Request) {
	var req map[string]interface{}
	if err := readJSON(r, &req); err != nil {
		writeError(w, http.StatusBadRequest, "invalid request")
		return
	}
	result, err := h.client.ReleaseReserve(r.Context(), req)
	if err != nil {
		writeError(w, http.StatusInternalServerError, err.Error())
		return
	}
	writeJSON(w, http.StatusOK, result)
}

// GET /api/v1/wms/balance?warehouse_id=...&item_id=...
func (h *WMSHandler) GetBalance(w http.ResponseWriter, r *http.Request) {
	req := map[string]interface{}{
		"warehouse_id": r.URL.Query().Get("warehouse_id"),
		"item_id":      r.URL.Query().Get("item_id"),
	}
	result, err := h.client.GetBalance(r.Context(), req)
	if err != nil {
		writeError(w, http.StatusInternalServerError, err.Error())
		return
	}
	writeJSON(w, http.StatusOK, result)
}

// GET /api/v1/wms/balances?warehouse_id=...&item_id=...&page=0&size=20
func (h *WMSHandler) ListBalances(w http.ResponseWriter, r *http.Request) {
	req := map[string]interface{}{
		"warehouse_id": r.URL.Query().Get("warehouse_id"),
		"item_id":      r.URL.Query().Get("item_id"),
		"page":         r.URL.Query().Get("page"),
		"size":         r.URL.Query().Get("size"),
	}
	result, err := h.client.ListBalances(r.Context(), req)
	if err != nil {
		writeError(w, http.StatusInternalServerError, err.Error())
		return
	}
	writeJSON(w, http.StatusOK, result)
}

// POST /api/v1/wms/moves/{id}/post
func (h *WMSHandler) PostStockMove(w http.ResponseWriter, r *http.Request) {
	// Extract ID from path: /api/v1/wms/moves/{id}/post
	parts := strings.Split(r.URL.Path, "/")
	var moveID string
	for i, p := range parts {
		if p == "moves" && i+1 < len(parts) {
			moveID = parts[i+1]
			break
		}
	}
	req := map[string]interface{}{"id": moveID}
	result, err := h.client.PostStockMove(r.Context(), req)
	if err != nil {
		writeError(w, http.StatusInternalServerError, err.Error())
		return
	}
	writeJSON(w, http.StatusOK, result)
}
