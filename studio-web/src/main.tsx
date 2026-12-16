import React from 'react';
import { createRoot } from 'react-dom/client';
import { Studio } from './components/Studio';
import { InMemoryModelApi } from './api/client';

const api = new InMemoryModelApi([
  {
    id: 'Customer',
    name: '客户',
    properties: [
      { name: 'name', type: 'string', required: true },
      { name: 'creditLevel', type: 'string', required: false },
    ],
  },
  {
    id: 'Order',
    name: '订单',
    properties: [
      { name: 'amount', type: 'decimal', required: true },
      { name: 'status', type: 'string', required: false },
    ],
  },
]);

const container = document.getElementById('root');
if (container) {
  createRoot(container).render(
    <React.StrictMode>
      <Studio api={api} />
    </React.StrictMode>,
  );
}
