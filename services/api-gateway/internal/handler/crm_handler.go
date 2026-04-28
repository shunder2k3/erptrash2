package handler

import (
	"net/http"
	"erp/services/api-gateway/internal/grpcclient"
)

type CRMHandler struct{ client *grpcclient.CRMClient }
func NewCRMHandler(c *grpcclient.CRMClient) *CRMHandler { return &CRMHandler{client: c} }

func (h *CRMHandler) CreateCustomer(w http.ResponseWriter, r *http.Request) { postAndReply(w, r, h.client.CreateCustomer, http.StatusCreated) }
func (h *CRMHandler) GetCustomer(w http.ResponseWriter, r *http.Request) { getByPathID(w, r, "customers", h.client.GetCustomer) }
func (h *CRMHandler) ListCustomers(w http.ResponseWriter, r *http.Request) { queryForward(w, r, h.client.ListCustomers, "org_id") }
func (h *CRMHandler) CreditCheck(w http.ResponseWriter, r *http.Request) { postAndReply(w, r, h.client.CreditCheck, http.StatusOK) }
func (h *CRMHandler) CreateLead(w http.ResponseWriter, r *http.Request) { postAndReply(w, r, h.client.CreateLead, http.StatusCreated) }
func (h *CRMHandler) GetLead(w http.ResponseWriter, r *http.Request) { getByPathID(w, r, "leads", h.client.GetLead) }
func (h *CRMHandler) ListLeads(w http.ResponseWriter, r *http.Request) { queryForward(w, r, h.client.ListLeads, "org_id", "stage") }
func (h *CRMHandler) UpdateLeadStage(w http.ResponseWriter, r *http.Request) { postWithPathID(w, r, "leads", h.client.UpdateLeadStage) }
func (h *CRMHandler) CreateSO(w http.ResponseWriter, r *http.Request) { postAndReply(w, r, h.client.CreateSO, http.StatusCreated) }
func (h *CRMHandler) GetSO(w http.ResponseWriter, r *http.Request) { getByPathID(w, r, "sos", h.client.GetSO) }
func (h *CRMHandler) ListSOs(w http.ResponseWriter, r *http.Request) { queryForward(w, r, h.client.ListSOs, "org_id", "status") }
func (h *CRMHandler) ApproveSO(w http.ResponseWriter, r *http.Request) { postWithPathID(w, r, "sos", h.client.ApproveSO) }
func (h *CRMHandler) CreateDO(w http.ResponseWriter, r *http.Request) { postAndReply(w, r, h.client.CreateDO, http.StatusCreated) }
func (h *CRMHandler) GetDO(w http.ResponseWriter, r *http.Request) { getByPathID(w, r, "dos", h.client.GetDO) }
func (h *CRMHandler) ShipDO(w http.ResponseWriter, r *http.Request) { postWithPathID(w, r, "dos", h.client.ShipDO) }
func (h *CRMHandler) ConfirmDelivery(w http.ResponseWriter, r *http.Request) { postWithPathID(w, r, "dos", h.client.ConfirmDelivery) }
func (h *CRMHandler) CreateInvoice(w http.ResponseWriter, r *http.Request) { postAndReply(w, r, h.client.CreateInvoice, http.StatusCreated) }
func (h *CRMHandler) GetInvoice(w http.ResponseWriter, r *http.Request) { getByPathID(w, r, "invoices", h.client.GetInvoice) }
func (h *CRMHandler) RecordPayment(w http.ResponseWriter, r *http.Request) { postWithPathID(w, r, "invoices", h.client.RecordPayment) }
