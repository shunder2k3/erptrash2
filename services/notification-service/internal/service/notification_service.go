package service

import (
	"context"
	"log"

	"erp/services/notification-service/internal/repo"

	"github.com/redis/go-redis/v9"
)

type NotifService struct {
	repo  *repo.NotifRepo
	redis *redis.Client
}

func NewNotifService(r *repo.NotifRepo, rdb *redis.Client) *NotifService {
	return &NotifService{repo: r, redis: rdb}
}

type SendInput struct {
	OrgID  string
	UserID string
	Title  string
	Body   string
	Module string
	RefID  string
}

func (s *NotifService) Send(ctx context.Context, in SendInput) error {
	n := &repo.Notification{
		OrgID:  in.OrgID,
		UserID: in.UserID,
		Title:  in.Title,
		Body:   in.Body,
		Module: in.Module,
		RefID:  in.RefID,
	}
	if err := s.repo.Create(ctx, n); err != nil {
		return err
	}
	// Increment unread count in Redis
	key := "notif:unread:" + in.UserID
	s.redis.Incr(ctx, key)
	log.Printf("notification sent to user %s: %s", in.UserID, in.Title)
	return nil
}

func (s *NotifService) List(ctx context.Context, userID string, limit int) ([]repo.Notification, error) {
	if limit <= 0 {
		limit = 20
	}
	return s.repo.ListByUser(ctx, userID, limit)
}

func (s *NotifService) GetUnreadCount(ctx context.Context, userID string) (int64, error) {
	val, err := s.redis.Get(ctx, "notif:unread:"+userID).Int64()
	if err == redis.Nil {
		return 0, nil
	}
	return val, err
}

func (s *NotifService) MarkRead(ctx context.Context, userID string) error {
	return s.redis.Set(ctx, "notif:unread:"+userID, 0, 0).Err()
}
