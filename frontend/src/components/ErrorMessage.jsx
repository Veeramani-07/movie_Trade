import React from 'react';

const ErrorMessage = ({ message, onRetry }) => (
  <div className="flex flex-col items-center justify-center py-16 gap-4">
    <div className="text-5xl">⚠️</div>
    <p className="text-red-400 text-center max-w-md">{message}</p>
    {onRetry && (
      <button onClick={onRetry} className="btn-primary text-sm py-2 px-6">Try Again</button>
    )}
  </div>
);

export default ErrorMessage;
