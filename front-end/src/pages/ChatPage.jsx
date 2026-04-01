import React, { useState, useEffect, useRef } from 'react';
import './ChatPage.css';

const ChatPage = ({ targetRoleFilter }) => {
    const [interlocutors, setInterlocutors] = useState([]);
    const [selectedPartner, setSelectedPartner] = useState(null);
    const [messages, setMessages] = useState([]);
    const [newMessage, setNewMessage] = useState('');
    const [loading, setLoading] = useState(true);
    
    const userId = localStorage.getItem('userId');
    const userRole = localStorage.getItem('userRole');
    const userName = localStorage.getItem('userDisplayName');
    const token = localStorage.getItem('token');
    
    const messagesEndRef = useRef(null);

    const scrollToBottom = () => {
        messagesEndRef.current?.scrollIntoView({ behavior: "smooth" });
    };

    useEffect(() => {
        if (userId && userRole) {
            fetchInterlocutors();
        }
    }, [userId, userRole]);

    useEffect(() => {
        if (selectedPartner) {
            fetchMessages();
            const interval = setInterval(fetchMessages, 3000); // Poll every 3s
            return () => clearInterval(interval);
        }
    }, [selectedPartner]);

    useEffect(() => {
        scrollToBottom();
    }, [messages]);

    const fetchInterlocutors = async () => {
        try {
            const response = await fetch(`/api/chat/interlocutors/${userId}/${userRole}`, {
                headers: { 'Authorization': `Bearer ${token}` }
            });
            if (response.ok) {
                const data = await response.json();
                const filteredData = targetRoleFilter 
                    ? data.filter(i => targetRoleFilter.includes(i.role)) 
                    : data;
                setInterlocutors(filteredData);
                if (filteredData.length > 0 && (!selectedPartner || !filteredData.find(p => p.id === selectedPartner.id))) {
                    setSelectedPartner(filteredData[0]);
                } else if (filteredData.length === 0) {
                    setSelectedPartner(null);
                }
            }
        } catch (error) {
            console.error("Error fetching interlocutors", error);
        } finally {
            setLoading(false);
        }
    };

    const fetchMessages = async () => {
        if (!selectedPartner) return;
        try {
            const response = await fetch(`/api/chat/conversation/${userId}/${selectedPartner.id}`, {
                headers: { 'Authorization': `Bearer ${token}` }
            });
            if (response.ok) {
                const data = await response.json();
                setMessages(data);
            }
        } catch (error) {
            console.error("Error fetching messages", error);
        }
    };

    const handleSendMessage = async (e) => {
        e.preventDefault();
        if (!newMessage.trim() || !selectedPartner) return;

        const chatMessage = {
            senderId: userId,
            senderName: userName,
            senderRole: userRole,
            receiverId: selectedPartner.id,
            receiverName: selectedPartner.name,
            receiverRole: selectedPartner.role,
            content: newMessage
        };

        try {
            const response = await fetch('/api/chat/send', {
                method: 'POST',
                headers: {
                    'Content-Type': 'application/json',
                    'Authorization': `Bearer ${token}`
                },
                body: JSON.stringify(chatMessage)
            });
            if (response.ok) {
                setNewMessage('');
                fetchMessages();
            }
        } catch (error) {
            console.error("Error sending message", error);
        }
    };

    if (loading) return <div className="chat-loading">Chargement de la messagerie...</div>;

    return (
        <div className="chat-container">
            <div className="chat-sidebar">
                <div className="sidebar-header">
                    <h3>Conversations</h3>
                </div>
                <div className="interlocutors-list">
                    {interlocutors.length === 0 && <p className="no-contacts">Aucun contact disponible</p>}
                    {interlocutors.map(partner => (
                        <div 
                            key={partner.id} 
                            className={`interlocutor-item ${selectedPartner?.id === partner.id ? 'active' : ''}`}
                            onClick={() => setSelectedPartner(partner)}
                        >
                            <div className="avatar">{partner.name.charAt(0)}</div>
                            <div className="partner-info">
                                <span className="partner-name">{partner.name}</span>
                                <span className="partner-role">{partner.role}</span>
                            </div>
                        </div>
                    ))}
                </div>
            </div>
            
            <div className="chat-main">
                {selectedPartner ? (
                    <>
                        <div className="chat-header">
                            <div className="avatar">{selectedPartner.name.charAt(0)}</div>
                            <div className="header-info">
                                <h4>{selectedPartner.name}</h4>
                                <span>{selectedPartner.role}</span>
                            </div>
                        </div>
                        <div className="messages-display">
                            {messages.map((msg, index) => (
                                <div key={index} className={`message-wrapper ${msg.senderId === userId ? 'sent' : 'received'}`}>
                                    <div className="message-content">
                                        <p>{msg.content}</p>
                                        <span className="message-time">
                                            {new Date(msg.createdAt).toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' })}
                                        </span>
                                    </div>
                                </div>
                            ))}
                            <div ref={messagesEndRef} />
                        </div>
                        <form className="chat-input-area" onSubmit={handleSendMessage}>
                            <input 
                                type="text" 
                                placeholder="Écrivez votre message..." 
                                value={newMessage}
                                onChange={(e) => setNewMessage(e.target.value)}
                            />
                            <button type="submit" disabled={!newMessage.trim()}>
                                <svg viewBox="0 0 24 24" width="24" height="24">
                                    <path fill="currentColor" d="M2.01 21L23 12 2.01 3 2 10l15 2-15 2z" />
                                </svg>
                            </button>
                        </form>
                    </>
                ) : (
                    <div className="no-selection">
                        <div className="no-selection-content">
                            <i className="chat-icon">💬</i>
                            <h3>Bienvenue dans votre messagerie</h3>
                            <p>Sélectionnez un contact pour commencer à discuter.</p>
                        </div>
                    </div>
                )}
            </div>
        </div>
    );
};

export default ChatPage;
