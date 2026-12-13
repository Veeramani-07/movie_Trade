import { Client } from '@stomp/stompjs';
import SockJS from 'sockjs-client';

const WS_URL = process.env.REACT_APP_WS_URL || 'http://localhost:8080/ws';

let stompClient = null;
let subscriptions = {};

export const connectWebSocket = (onConnected, onError) => {
  stompClient = new Client({
    webSocketFactory: () => new SockJS(WS_URL),
    reconnectDelay: 3000,
    onConnect: () => { if (onConnected) onConnected(); },
    onStompError: (frame) => { if (onError) onError(frame); },
  });
  stompClient.activate();
  return stompClient;
};

export const disconnectWebSocket = () => {
  if (stompClient) {
    Object.values(subscriptions).forEach(sub => sub.unsubscribe());
    subscriptions = {};
    stompClient.deactivate();
    stompClient = null;
  }
};

export const subscribeToRoom = (roomCode, callback) => {
  if (!stompClient?.connected) return;
  const key = `room_${roomCode}`;
  if (subscriptions[key]) subscriptions[key].unsubscribe();
  subscriptions[key] = stompClient.subscribe(`/topic/room/${roomCode}`, msg => {
    callback(JSON.parse(msg.body));
  });
};

export const subscribeToGame = (gameId, callback) => {
  if (!stompClient?.connected) return;
  const key = `game_${gameId}`;
  if (subscriptions[key]) subscriptions[key].unsubscribe();
  subscriptions[key] = stompClient.subscribe(`/topic/game/${gameId}`, msg => {
    callback(JSON.parse(msg.body));
  });
};

export const subscribeToAuction = (roomCode, callback) => {
  if (!stompClient?.connected) return;
  const key = `auction_${roomCode}`;
  if (subscriptions[key]) subscriptions[key].unsubscribe();
  subscriptions[key] = stompClient.subscribe(`/topic/auction/${roomCode}`, msg => {
    callback(JSON.parse(msg.body));
  });
};

// emoji reactions and chat of an auction room
export const subscribeToAuctionSocial = (roomCode, callback) => {
  if (!stompClient?.connected) return;
  const key = `auction_social_${roomCode}`;
  if (subscriptions[key]) subscriptions[key].unsubscribe();
  subscriptions[key] = stompClient.subscribe(`/topic/auction/${roomCode}/social`, msg => {
    callback(JSON.parse(msg.body));
  });
};

export const sendRoomJoin = (roomCode, username) => {
  if (!stompClient?.connected) return;
  stompClient.publish({
    destination: `/app/room/${roomCode}/join`,
    body: JSON.stringify({ username }),
  });
};

export const sendPlayerReady = (roomCode, playerToken, ready) => {
  if (!stompClient?.connected) return;
  stompClient.publish({
    destination: `/app/room/${roomCode}/ready`,
    body: JSON.stringify({ playerToken, ready: String(ready) }),
  });
};

export const sendPlayerLeave = (roomCode, playerToken) => {
  if (!stompClient?.connected) return;
  stompClient.publish({
    destination: `/app/room/${roomCode}/leave`,
    body: JSON.stringify({ playerToken }),
  });
};

export const sendGameStarted = (roomCode, gameId) => {
  if (!stompClient?.connected) return;
  stompClient.publish({
    destination: `/app/room/${roomCode}/start`,
    body: JSON.stringify({ gameId }),
  });
};

export const sendRanking = (gameId, movieId, rankPosition, playerToken) => {
  if (!stompClient?.connected) return;
  stompClient.publish({
    destination: `/app/game/${gameId}/rank`,
    body: JSON.stringify({ movieId, rankPosition, playerToken }),
  });
};

export const isConnected = () => stompClient?.connected || false;
